package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.PlayerCombatTracker;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Sound;
import org.bukkit.util.Vector;

import java.util.EnumSet;

/** Uses the special attack of the squad. Each has a windup to see, and an opening afterwards. */
public final class TechniqueGoal extends Goal {

    private static final int CRY_RANGE = 14;
    private static final int CRY_FURY = 140;
    private static final double CHARGE_SPEED = 0.75;
    private static final double CHARGE_DAMAGE = 1.3;
    private static final double CHARGE_OVERSHOOT = 2.5;
    private static final double LANE_WIDTH = 1.6;
    private static final double POUNCE_RADIUS = 1.2;
    private static final double CRY_RADIUS = 3;
    private static final double POUNCE_DAMAGE = 1;
    private static final double GRAVITY = 0.08;
    private static final int CHECK_TICKS = 5;

    private enum Phase { WINDUP, MOVING, RECOVERY, DONE }

    private final AetherBaseMob mob;
    private Technique technique;
    private Phase phase = Phase.DONE;
    private int phaseEnd;
    private Vec3 direction;
    private Telegraph area;
    private double laneLength;
    private float healthBefore;
    private int nextCheck;

    public TechniqueGoal(AetherBaseMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        if (mob.tickCount < nextCheck) return false;
        nextCheck = mob.tickCount + CHECK_TICKS;
        Squad squad = mob.getSquad();
        LivingEntity target = mob.getTarget();
        if (squad == null || target == null || !mob.usesTactics() || mob.hasOwnTechniques() || mob.shouldSuppressCombatGoalsFromBehavior()) return false;
        technique = squad.tactician().technique();
        if (technique == null || technique.pause() == 0 || !squad.tactician().mayUseTechnique() || mob.getTactics().isOutOfReach()
                || mob.getTactics().isManeuvering() && mob.getTactics().order().resolute() || !mob.onGround()
                || !mob.getSensing().hasLineOfSight(target)) return false;
        double distance = mob.distanceTo(target);
        boolean ranged = mob.getTactics().isRanged();
        boolean level = Math.abs(target.getY() - mob.getY()) < 1.5;
        return switch (technique) {
            case CHARGE -> !ranged && level && distance > 5 && distance < 11 && isPathClear(target);
            case POUNCE -> !ranged && level && distance > 3.5 && distance < 7;
            case NET -> distance > 4 && distance < 12;
            case WAR_CRY -> mob == squad.tactician().leader() && distance > 3
                    && squad.members().stream().filter(member -> member.getTarget() != null).count() >= 2;
            case SHIELDS, FRENZY -> false;
        } && reserve(target);
    }

    private boolean reserve(LivingEntity target) {
        return technique == Technique.WAR_CRY || !(target instanceof Player player)
                || PlayerCombatTracker.getInstance().tryBeginWindup(player.getUUID(), mob.getUUID(), windup());
    }

    private int windup() {
        return switch (technique) {
            case CHARGE -> 20;
            case POUNCE -> 12;
            case NET -> 18;
            default -> 35;
        };
    }

    private boolean isPathClear(LivingEntity target) {
        Vec3 way = target.position().subtract(mob.position());
        for (double share = 0.25; share < 1; share += 0.25) {
            Vec3 place = mob.position().add(way.scale(share));
            Vec3 floor = TerrainSearch.standingPlace(mob, place.x, place.y, place.z);
            if (floor == null || Math.abs(floor.y - place.y) > 1) return false;
        }
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return phase != Phase.DONE;
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        mob.getSquad().tactician().usedTechnique();
        enter(Phase.WINDUP, windup());
        healthBefore = mob.getHealth();
        mob.getNavigation().stop();
        mob.stopUsingItem();
        if (mob.getTarget() != null) warn(mob.getTarget());
        switch (technique) {
            case CHARGE -> Cues.windup(mob, Sound.ENTITY_RAVAGER_STEP, 0.6f);
            case POUNCE -> Cues.windup(mob, Sound.ENTITY_WOLF_GROWL, 1.2f);
            case NET -> Cues.windup(mob, Sound.ITEM_LEAD_TIED, 0.7f);
            default -> {
                if (mob.getSquad().tactician().style().speaks()) {
                    mob.getSquad().tactician().shout(mob, "aether.shout.war_cry");
                    Cues.sound(mob, Sound.EVENT_RAID_HORN, 6, 1.2f);
                } else {
                    Cues.sound(mob, Sound.ENTITY_RAVAGER_ROAR, 1.5f, 1.2f);
                }
            }
        }
    }

    @Override
    public void stop() {
        phase = Phase.DONE;
        direction = null;
        if (area != null) area.close();
        area = null;
        mob.getTactics().setAction(null);
        PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
        mob.setAggressive(mob.getTarget() != null);
    }

    private void enter(Phase next, int ticks) {
        phase = next;
        phaseEnd = mob.tickCount + ticks;
        mob.getTactics().setAction(technique.id() + " " + next.name().toLowerCase(java.util.Locale.ROOT));
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (Tactician.isStunned(mob) || phase == Phase.WINDUP && target == null) {
            phase = Phase.DONE;
            return;
        }
        int left = phaseEnd - mob.tickCount;
        switch (phase) {
            case WINDUP -> {
                // The direction is fixed a moment before, so that there is time to step aside
                if (technique == Technique.WAR_CRY || left > 6) mob.lookAt(target, 180, 180);
                if (left >= 6) aim(target);
                if (left == 6) direction = target.position().subtract(mob.position());
                if (technique == Technique.WAR_CRY && mob.getHealth() < healthBefore) {
                    Cues.sound(mob, Sound.ENTITY_VILLAGER_NO, 1, 0.6f);
                    mob.getSquad().tactician().falter(mob, 30);
                    phase = Phase.DONE;
                } else if (left <= 0) {
                    act(target);
                }
            }
            case MOVING -> move(target, left);
            case RECOVERY -> {
                if (left <= 0) phase = Phase.DONE;
            }
            case DONE -> {
            }
        }
    }

    /** Shows on the ground where the attack will hit. */
    private void warn(LivingEntity target) {
        var self = mob.getBukkitLivingEntity();
        switch (technique) {
            case CHARGE -> {
                laneLength = target.position().subtract(mob.position()).horizontalDistance() + CHARGE_OVERSHOOT;
                area = Telegraph.lane(self.getLocation(), way(target), laneLength, LANE_WIDTH);
            }
            case POUNCE -> area = Telegraph.circle(target.getBukkitEntity().getLocation(), POUNCE_RADIUS);
            case WAR_CRY -> area = Telegraph.circle(self.getLocation(), CRY_RADIUS).style(TelegraphStyle.BLOOD).aura().gather();
            default -> {
                return;
            }
        }
        area.by(self).charge(windup()).show();
    }

    private void aim(LivingEntity target) {
        if (area == null) return;
        if (technique == Technique.POUNCE) {
            area.move(target.getBukkitEntity().getLocation());
        } else if (technique == Technique.CHARGE) {
            Vector way = way(target);
            area.face(way);
            area.move(mob.getBukkitEntity().getLocation().add(way.multiply(laneLength / 2)));
        }
    }

    private Vector way(LivingEntity target) {
        Vec3 way = target.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
        return new Vector(way.x, 0, way.z);
    }

    private void act(LivingEntity target) {
        PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
        if (direction == null) direction = target.position().subtract(mob.position());
        double distance = direction.horizontalDistance();
        switch (technique) {
            case CHARGE -> {
                direction = direction.multiply(1, 0, 1).normalize().scale(CHARGE_SPEED);
                enter(Phase.MOVING, (int) Math.ceil((distance + CHARGE_OVERSHOOT) / CHARGE_SPEED));
            }
            case POUNCE -> {
                int ticks = Math.max(8, (int) Math.ceil(distance / 0.6));
                direction = direction.multiply(1, 0, 1).scale(1.0 / ticks);
                mob.setDeltaMovement(direction.x, GRAVITY * ticks / 2, direction.z);
                mob.setOnGround(false);
                mob.needsSync = true;
                enter(Phase.MOVING, ticks + 4);
            }
            case NET -> {
                mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
                ThrownNet.throwAt(mob, target);
                enter(Phase.RECOVERY, 10);
            }
            default -> {
                for (AetherBaseMob member : mob.getSquad().members()) {
                    if (member.isAlive() && member.distanceTo(mob) <= CRY_RANGE) member.getTactics().enrage(CRY_FURY);
                }
                enter(Phase.RECOVERY, 10);
            }
        }
        direction = technique == Technique.NET || technique == Technique.WAR_CRY ? null : direction;
    }

    private void move(LivingEntity target, int left) {
        boolean charges = technique == Technique.CHARGE;
        mob.setDeltaMovement(direction.x, mob.getDeltaMovement().y, direction.z);
        mob.resetFallDistance();
        if (target != null && mob.getBoundingBox().inflate(0.5, 0.2, 0.5).intersects(target.getBoundingBox()) && mob.isValidCombatTarget(target)) {
            hit(target, charges ? CHARGE_DAMAGE : POUNCE_DAMAGE, charges ? 1.1 : 0.5);
            recover(15);
        } else if (left <= 0 || mob.horizontalCollision) {
            recover(charges ? 35 : 20);
        }
    }

    private void recover(int ticks) {
        mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
        direction = null;
        enter(Phase.RECOVERY, ticks);
    }

    private void hit(LivingEntity target, double share, double knockback) {
        mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        var source = mob.damageSources().mobAttack(mob);
        CraftPDamageType type = mob.getTactics().damageType();
        float damage = (float) (mob.getAttributeValue(type.advantage) * share);
        if (target.hurtServer((ServerLevel) mob.level(), source, damage, type)) {
            target.knockback(knockback, mob.getX() - target.getX(), mob.getZ() - target.getZ(), source, damage, mob, EntityKnockbackEvent.Cause.ENTITY_ATTACK);
        }
    }
}
