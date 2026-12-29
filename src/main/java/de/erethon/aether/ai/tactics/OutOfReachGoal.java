package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.PlayerCombatTracker;
import de.erethon.aether.qxl.QxlInstanceScope;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Sound;

import java.util.EnumSet;

/** What melee mobs do about an opponent on a ledge: jump up, throw stones, or get out of sight and wait there. */
public final class OutOfReachGoal extends Goal {

    private static final int LEAP_WINDUP = 10;
    private static final int LEAP_PAUSE = 50;
    private static final int LEAP_TIMEOUT = 40;
    private static final double MAX_LEAP_HEIGHT = 3.2;
    private static final double MAX_LEAP_DEPTH = 3;
    private static final double MAX_LEAP_DISTANCE = 6;
    private static final float MAX_LEAPER_WIDTH = 1.5f;
    private static final double LEAP_CLEARANCE = 0.7;
    private static final double MAX_AIR_SPEED = 0.7;

    private static final int THROW_WINDUP = 15;
    private static final int THROW_PAUSE = 45;
    private static final double MAX_THROW_DISTANCE = 16;

    private static final int PATIENCE_TICKS = 100;
    private static final int SEARCH_PAUSE = 40;
    private static final double MIN_LEAP_START = 1.5;
    private static final double MIN_THROW_START = 4;
    private static final double MAX_THROW_START = 12;
    private static final double MIN_COVER = 4;
    private static final double MAX_COVER = 14;
    private static final double COVER_SPEED = 1.3;
    private static final int HEAL_AFTER = 60;
    private static final int HEAL_TICKS = 20;
    private static final float HEAL = 0.05f;

    private enum Action { NONE, LEAP_WINDUP, LEAPING, THROW_WINDUP }

    private record Jump(double speed, int ticks) {
    }

    private final AetherBaseMob mob;
    private Action action = Action.NONE;
    private int actionAt;
    private int nextAction;
    private int lastAction;
    private Vec3 landing;
    private int landingAt;
    private boolean struck;
    private Vec3 cover;
    private int nextSearch;
    private Vec3 vantage;
    private int nextVantage;
    private int hiddenSince;

    public OutOfReachGoal(AetherBaseMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        return target != null && mob.getTactics().isOutOfReach() && !mob.shouldSuppressCombatGoalsFromBehavior()
                && mob.isValidCombatTarget(target);
    }

    @Override
    public boolean canContinueToUse() {
        return action == Action.LEAPING || canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        action = Action.NONE;
        lastAction = mob.tickCount;
        nextAction = mob.tickCount + mob.getRandom().nextInt(10);
        cover = null;
        vantage = null;
        nextVantage = mob.tickCount;
        hiddenSince = -1;
        mob.setAggressive(true);
        mob.getNavigation().stop();
    }

    @Override
    public void stop() {
        PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
        action = Action.NONE;
        mob.setAggressive(false);
        mob.getNavigation().stop();
    }

    /** What the mob is doing, for the debug view. */
    public String describe() {
        if (action != Action.NONE) return action.name().toLowerCase().replace('_', ' ');
        if (vantage != null) return "going to a better spot";
        return hiddenSince >= 0 ? "hidden" : cover == null ? "waiting" : "taking cover";
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (action == Action.LEAPING) {
            leap(target);
            return;
        }
        if (target == null) return;
        mob.getLookControl().setLookAt(target, 30, 30);
        boolean canSee = mob.getSensing().hasLineOfSight(target);
        int now = mob.tickCount;

        if (action != Action.NONE) {
            if (now < actionAt) return;
            PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
            if (action == Action.LEAP_WINDUP && canSee && (landing = findLanding(mob.position(), target)) != null) {
                jump();
                return;
            }
            if (action == Action.THROW_WINDUP && canSee) {
                mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
                ThrownStone.throwAt(mob, target);
            }
            nextAction = now + (action == Action.LEAP_WINDUP ? LEAP_PAUSE : THROW_PAUSE) + mob.getRandom().nextInt(20);
            action = Action.NONE;
            return;
        }

        if (canSee && now >= nextAction) {
            if (canLeap() && findLanding(mob.position(), target) != null) {
                begin(Action.LEAP_WINDUP, LEAP_WINDUP, target);
                return;
            }
            if (canThrow(target)) {
                begin(Action.THROW_WINDUP, THROW_WINDUP, target);
                return;
            }
        }
        if (vantage != null) {
            if (!mob.getNavigation().isDone()) return;
            vantage = null;
        }
        if (now >= nextAction && now >= nextVantage && TerrainSearch.hasBudget()) {
            nextVantage = now + SEARCH_PAUSE;
            vantage = findVantage(target);
            if (vantage != null) {
                cover = null;
                hiddenSince = -1;
                mob.getNavigation().moveTo(vantage.x, vantage.y, vantage.z, 0, COVER_SPEED);
                return;
            }
        }
        // Somebody who can still do something stays for it, unless there are archers to leave it to
        boolean leavesItToArchers = mob.getSquad() != null && mob.getSquad().hasShooterAt(target);
        if (leavesItToArchers || !canSee || hiddenSince >= 0 || now - lastAction > PATIENCE_TICKS || mob.hurtTime > 0 && !isThrower() && !canLeap()) hide(target, canSee);
    }

    private void begin(Action next, int ticks, LivingEntity target) {
        if (target instanceof Player player
                && !PlayerCombatTracker.getInstance().tryBeginWindup(player.getUUID(), mob.getUUID(), ticks)) return;
        action = next;
        actionAt = mob.tickCount + ticks;
        lastAction = mob.tickCount;
        cover = null;
        hiddenSince = -1;
        mob.getNavigation().stop();
        var entity = mob.getBukkitEntity();
        var cue = entity.getLocation().add(0, mob.getEyeHeight() + 0.25, 0);
        boolean seen = false;
        for (var viewer : entity.getTrackedBy()) {
            if (!viewer.canSee(entity) || viewer.getLocation().distanceSquared(cue) > 24 * 24 || !QxlInstanceScope.canInteract(mob, viewer)) continue;
            if (next == Action.THROW_WINDUP) {
                viewer.playSound(entity, Sound.BLOCK_STONE_HIT, 1, 0.7f);
            } else {
                viewer.playSound(entity, Sound.ENTITY_PLAYER_ATTACK_NODAMAGE, 0.75f, 0.5f);
            }
            seen = true;
        }
        if (seen) Cues.flash(mob);
    }

    /** A place from where a leap or a throw would work. */
    private Vec3 findVantage(LivingEntity target) {
        boolean leaps = canLeap();
        if (!leaps && !isThrower() || mob.getSquad() != null && mob.getSquad().hasShooterAt(target)) return null;
        Vec3 center = new Vec3(target.getX(), mob.getY(), target.getZ());
        return TerrainSearch.best(mob, center, leaps ? MIN_LEAP_START : MIN_THROW_START, leaps ? MAX_LEAP_DISTANCE : MAX_THROW_START, place -> {
            if (!mob.mayGoTo(place) || !TerrainSearch.isClear(mob, place.add(0, mob.getEyeHeight(), 0), target.getEyePosition())
                    || leaps && findLanding(place, target) == null) return TerrainSearch.UNSUITABLE;
            return -place.distanceToSqr(mob.position());
        });
    }

    // Stones

    private boolean isThrower() {
        return FightingStyle.hasHands(mob.getData().getDisplayType());
    }

    private boolean canThrow(LivingEntity target) {
        return isThrower() && mob.distanceToSqr(target) <= MAX_THROW_DISTANCE * MAX_THROW_DISTANCE
                && (mob.getSquad() == null || !mob.getSquad().hasShooterAt(target));
    }

    // Leaps

    private boolean canLeap() {
        return !isThrower() && mob.getBbWidth() <= MAX_LEAPER_WIDTH && mob.onGround() && !mob.isInLiquid();
    }

    /** Where a leap from a place would end: next to the opponent if there is room, otherwise right at them. */
    private Vec3 findLanding(Vec3 from, LivingEntity target) {
        Vec3 best = null;
        double distance = (mob.getBbWidth() + target.getBbWidth()) / 2 + 0.3;
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * i / 4;
            Vec3 place = TerrainSearch.standingAt(mob, target.getX() + Math.cos(angle) * distance, target.getY(), target.getZ() + Math.sin(angle) * distance);
            if (place != null && (best == null || place.distanceToSqr(from) < best.distanceToSqr(from))) best = place;
        }
        if (best == null) best = target.position();
        Vec3 way = best.subtract(from);
        if (way.y > MAX_LEAP_HEIGHT || way.y < -MAX_LEAP_DEPTH || way.horizontalDistance() > MAX_LEAP_DISTANCE) return null;
        double height = Math.max(0, way.y) + LEAP_CLEARANCE;
        if (!mob.level().noCollision(mob, mob.getBoundingBox().move(from.subtract(mob.position())).expandTowards(0, height, 0))) return null;
        return TerrainSearch.isClear(mob, from.add(0, height + 0.2, 0), best.add(0, 0.5, 0)) ? best : null;
    }

    private void jump() {
        Jump jump = calculateJump(landing.y - mob.getY());
        action = Action.LEAPING;
        actionAt = mob.tickCount;
        landingAt = mob.tickCount + jump.ticks();
        struck = false;
        mob.setDeltaMovement(0, jump.speed(), 0);
        mob.setOnGround(false);
        mob.needsSync = true;
        steer();
    }

    private Jump calculateJump(double height) {
        double gravity = mob.getGravity();
        for (double speed = 0.42; ; speed += 0.03) {
            double y = 0;
            double velocity = speed;
            double top = 0;
            int ticks = 0;
            while (ticks < LEAP_TIMEOUT && (velocity > 0 || y > height)) {
                y += velocity;
                velocity = (velocity - gravity) * 0.98;
                top = Math.max(top, y);
                ticks++;
            }
            if (top >= Math.max(0, height) + LEAP_CLEARANCE || speed > 1.2) return new Jump(speed, Math.max(1, ticks));
        }
    }

    /** Keeps the mob on course. Walls stop it until it has risen above their edge. */
    private void steer() {
        Vec3 way = landing.subtract(mob.position()).multiply(1, 0, 1).scale(1.0 / Math.max(1, landingAt - mob.tickCount));
        if (way.length() > MAX_AIR_SPEED) way = way.normalize().scale(MAX_AIR_SPEED);
        mob.setDeltaMovement(way.x, mob.getDeltaMovement().y, way.z);
    }

    private void leap(LivingEntity target) {
        int ticks = mob.tickCount - actionAt;
        if (ticks > 2 && mob.onGround() || ticks > LEAP_TIMEOUT || mob.isInLiquid()) {
            action = Action.NONE;
            nextAction = mob.tickCount + LEAP_PAUSE + mob.getRandom().nextInt(20);
            mob.resetFallDistance();
            mob.getTactics().probeNow();
            return;
        }
        steer();
        mob.resetFallDistance();
        if (target == null || struck) return;
        mob.lookAt(target, 180, 180);
        if (mob.isWithinMeleeAttackRange(target) && mob.isValidCombatTarget(target) && mob.getSensing().hasLineOfSight(target)) {
            struck = true;
            mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            mob.doHurtTarget((ServerLevel) mob.level(), target);
        }
    }

    // Cover

    private void hide(LivingEntity target, boolean canSee) {
        int now = mob.tickCount;
        if (!canSee) {
            if (hiddenSince < 0) hiddenSince = now;
            int hidden = now - hiddenSince;
            if (hidden >= HEAL_AFTER && hidden % HEAL_TICKS == 0 && mob.getHealth() < mob.getMaxHealth()) {
                mob.setHealth(Math.min(mob.getMaxHealth(), mob.getHealth() + mob.getMaxHealth() * HEAL));
            }
            return;
        }
        hiddenSince = -1;
        if (now < nextSearch || cover != null && !mob.getNavigation().isDone() || !TerrainSearch.hasBudget()) return;
        nextSearch = now + SEARCH_PAUSE;
        Vec3 eyes = target.getEyePosition();
        cover = TerrainSearch.best(mob, mob.position(), MIN_COVER, MAX_COVER, place -> {
            if (!mob.mayGoTo(place)) return TerrainSearch.UNSUITABLE;
            boolean hidden = !TerrainSearch.isClear(mob, eyes, place.add(0, mob.getEyeHeight(), 0));
            return (hidden ? 20 : 0) + 0.4 * Math.sqrt(place.distanceToSqr(target.position())) - 0.5 * Math.sqrt(place.distanceToSqr(mob.position()));
        });
        if (cover != null) mob.getNavigation().moveTo(cover.x, cover.y, cover.z, 0, COVER_SPEED);
    }
}
