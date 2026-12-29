package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.PlayerCombatTracker;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Sound;

import java.util.EnumSet;

/** Shoots from behind the others, falls back from opponents who come close, and does not hit friends. */
public final class ArcherGoal extends Goal {

    private static final double MIN_RANGE = 10;
    private static final double TOO_CLOSE = 5;
    private static final double SWIPE_RANGE = 2.6;
    private static final double MIN_SPEED = 1;
    private static final double RETREAT_SPEED = 1.25;
    private static final int RETREAT_PAUSE = 60;
    private static final int SIDESTEP_PAUSE = 30;
    private static final int PULL_TICKS = 20;
    private static final int AIM_TICKS = 15;
    private static final int MIN_PAUSE = 20;
    private static final int SWIPE_WINDUP = 10;
    private static final int SWIPE_PAUSE = 30;
    private static final float STRAFE = 0.35f;

    private final AetherBaseMob mob;
    /** For mobs of bosses and encounters, which fight as they were made for. */
    private final Goal plain;
    private final double speed;
    private final int pause;
    private final double range;
    private boolean usesPlain;
    private boolean retreating;
    private int nextRetreat;
    private int nextStep;
    private int nextPath;
    private int nextShot;
    private int swipeAt = -1;
    private int nextSwipe;
    private float strafe = STRAFE;
    private int turnAt;

    public ArcherGoal(AetherBaseMob mob, Goal plain, double speed, int pause, double range) {
        this.mob = mob;
        this.plain = plain;
        this.speed = Math.max(MIN_SPEED, speed);
        this.pause = Math.max(MIN_PAUSE, pause);
        this.range = Math.max(MIN_RANGE, range);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean isReady() {
        LivingEntity target = mob.getTarget();
        MobTactics tactics = mob.getTactics();
        return target != null && target.isAlive() && tactics.isRanged() && tactics.firingSpot() == null && !tactics.isManeuvering()
                && !mob.shouldSuppressCombatGoalsFromBehavior();
    }

    @Override
    public boolean canUse() {
        usesPlain = !mob.usesTactics();
        return usesPlain ? plain.canUse() : isReady();
    }

    @Override
    public boolean canContinueToUse() {
        return usesPlain ? plain.canContinueToUse() : isReady();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        if (usesPlain) {
            plain.start();
            return;
        }
        mob.setAggressive(true);
        retreating = false;
        swipeAt = -1;
        nextPath = 0;
    }

    @Override
    public void stop() {
        if (usesPlain) {
            plain.stop();
            return;
        }
        PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
        mob.setAggressive(false);
        mob.setChargingCrossbow(false);
        mob.stopUsingItem();
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        if (usesPlain) {
            plain.tick();
            return;
        }
        LivingEntity target = mob.getTarget();
        if (target == null) return;
        int now = mob.tickCount;
        double distance = mob.distanceTo(target);
        boolean canSee = mob.getSensing().hasLineOfSight(target);
        if (swipeAt >= 0) {
            if (now >= swipeAt) swipe(target);
            return;
        }
        if (retreating && mob.getNavigation().isDone()) retreating = false;
        if (!retreating) mob.lookAt(target, 30, 30);

        if (distance < TOO_CLOSE && !retreating) {
            if (now >= nextRetreat && TerrainSearch.hasBudget()) {
                nextRetreat = now + RETREAT_PAUSE;
                Vec3 place = findRetreat(target);
                if (place != null) {
                    retreating = mob.getNavigation().moveTo(place.x, place.y, place.z, 0, RETREAT_SPEED);
                    if (retreating) {
                        mob.stopUsingItem();
                        mob.setChargingCrossbow(false);
                        return;
                    }
                }
            }
            if (canSee && distance < SWIPE_RANGE && now >= nextSwipe && beginSwipe(target)) return;
        }
        if (retreating) return;

        if (distance > range || !canSee) {
            if (now >= nextPath) {
                nextPath = now + 10;
                mob.getNavigation().moveTo(target, speed);
            }
        } else {
            keepPosition(target, now);
        }
        shoot(target, canSee, now);
    }

    private void keepPosition(LivingEntity target, int now) {
        if (now >= nextStep && friendInLine(mob.getEyePosition(), target) && TerrainSearch.hasBudget()) {
            nextStep = now + SIDESTEP_PAUSE;
            Vec3 place = TerrainSearch.best(mob, mob.position(), 2, 5, spot -> {
                Vec3 eyes = spot.add(0, mob.getEyeHeight(), 0);
                if (!mob.mayGoTo(spot) || !TerrainSearch.isClear(mob, eyes, target.getEyePosition()) || friendInLine(eyes, target)
                        || spot.distanceTo(target.position()) < TOO_CLOSE) return TerrainSearch.UNSUITABLE;
                return spot.y - target.getY() - 0.3 * spot.distanceTo(mob.position());
            });
            if (place != null) mob.getNavigation().moveTo(place.x, place.y, place.z, 0, speed);
            return;
        }
        if (now < nextStep) return;
        mob.getNavigation().stop();
        if (now >= turnAt) {
            turnAt = now + 30 + mob.getRandom().nextInt(30);
            strafe = -strafe;
        }
        mob.getMoveControl().strafe(0, strafe);
    }

    private void shoot(LivingEntity target, boolean canSee, int now) {
        ItemStack weapon = mob.getItemInHand(ProjectileUtil.getWeaponHoldingHand(mob, mob.isHolding(Items.BOW) ? Items.BOW : Items.CROSSBOW));
        boolean crossbow = weapon.is(Items.CROSSBOW);
        if (mob.isUsingItem()) {
            int pull = mob.getTicksUsingItem();
            if (crossbow) {
                if (pull < CrossbowItem.getChargeDuration(mob.getUseItem(), mob)) return;
                mob.releaseUsingItem();
                mob.setChargingCrossbow(false);
                nextShot = now + AIM_TICKS;
            } else if (pull >= PULL_TICKS && mayShoot(target, canSee)) {
                mob.stopUsingItem();
                mob.performRangedAttack(target, BowItem.getPowerForTime(pull));
                hasShot(now);
            }
            return;
        }
        if (crossbow && CrossbowItem.isCharged(weapon)) {
            if (now < nextShot || !mayShoot(target, canSee)) return;
            mob.performRangedAttack(target, 1);
            hasShot(now);
            return;
        }
        if (now < nextShot || !canSee) return;
        mob.startUsingItem(ProjectileUtil.getWeaponHoldingHand(mob, crossbow ? Items.CROSSBOW : Items.BOW));
        if (crossbow) mob.setChargingCrossbow(true);
    }

    private boolean mayShoot(LivingEntity target, boolean canSee) {
        return canSee && !friendInLine(mob.getEyePosition(), target) && (mob.getSquad() == null || mob.getSquad().tactician().mayShoot(mob));
    }

    private void hasShot(int now) {
        nextShot = now + pause + mob.getRandom().nextInt(15);
        if (mob.getSquad() != null) mob.getSquad().tactician().hasShot(mob);
    }

    private boolean friendInLine(Vec3 eyes, LivingEntity target) {
        if (mob.getSquad() == null) return false;
        Vec3 aim = target.getEyePosition();
        for (AetherBaseMob friend : mob.getSquad().members()) {
            if (friend != mob && friend.isAlive() && friend != target && friend.getBoundingBox().inflate(0.25).clip(eyes, aim).isPresent()) return true;
        }
        return false;
    }

    private Vec3 findRetreat(LivingEntity target) {
        Vec3 away = mob.position().subtract(target.position()).multiply(1, 0, 1);
        Vec3 center = mob.position().add(away.lengthSqr() < 0.01 ? Vec3.ZERO : away.normalize().scale(4));
        double current = mob.distanceTo(target);
        return TerrainSearch.best(mob, center, 1, 7, place -> {
            double distance = place.distanceTo(target.position());
            if (!mob.mayGoTo(place) || distance < current + 2) return TerrainSearch.UNSUITABLE;
            Vec3 eyes = place.add(0, mob.getEyeHeight(), 0);
            return Math.min(distance, 12) + (TerrainSearch.isClear(mob, eyes, target.getEyePosition()) ? 4 : 0)
                    + (friendInLine(place.add(0, 1, 0), target) ? 2 : 0) + Math.max(0, place.y - target.getY());
        });
    }

    private boolean beginSwipe(LivingEntity target) {
        if (target instanceof Player player
                && !PlayerCombatTracker.getInstance().tryBeginWindup(player.getUUID(), mob.getUUID(), SWIPE_WINDUP)) return false;
        swipeAt = mob.tickCount + SWIPE_WINDUP;
        mob.stopUsingItem();
        mob.setChargingCrossbow(false);
        mob.getNavigation().stop();
        Cues.windup(mob, Sound.ENTITY_PLAYER_ATTACK_NODAMAGE, 0.8f);
        return true;
    }

    private void swipe(LivingEntity target) {
        PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
        swipeAt = -1;
        nextSwipe = mob.tickCount + SWIPE_PAUSE;
        mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        if (mob.isWithinMeleeAttackRange(target) && mob.isValidCombatTarget(target) && mob.getSensing().hasLineOfSight(target)) {
            mob.doHurtTarget((ServerLevel) mob.level(), target);
        }
    }
}
