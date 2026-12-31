package de.erethon.aether.ai.goals;

import de.erethon.aether.ai.tactics.Cues;
import de.erethon.aether.ai.tactics.MobTactics;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.ModelledMob;
import de.erethon.aether.creature.PlayerCombatTracker;
import de.erethon.aether.qxl.QxlInstanceScope;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Sound;

import java.util.EnumSet;

/** Owns the approach, windup and recovery of an ordinary melee strike. */
public class AEMeleeAttackGoal extends Goal {

    private static final int WINDUP_TICKS = 10;
    private static final int RECOVERY_TICKS = 10;
    private static final double ATTACK_ARC_DOT = 0.5;
    private static final double CLOSE_IN_DISTANCE_SQR = 9;

    protected final PathfinderMob mob;
    private final double speedModifier;
    private final boolean followingTargetEvenIfNotSeen;
    private LivingEntity committedTarget;
    private Vec3 attackDirection;
    private int strikeAt;
    private int recoverUntil;
    private int nextPathAttempt;
    private Vec3 lastPathTarget;
    private LivingEntity lastChaseTarget;

    public AEMeleeAttackGoal(PathfinderMob mob, double speedModifier, boolean followingTargetEvenIfNotSeen) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.followingTargetEvenIfNotSeen = followingTargetEvenIfNotSeen;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive() && mob.canAttack(target)
                && (!(mob instanceof AetherBaseMob waiting) || !waiting.getTactics().isOutOfReach() && !waiting.getTactics().isManeuvering())
                && (!(mob instanceof AetherBaseMob base) || !base.shouldSuppressCombatGoalsFromBehavior())
                && (followsUnseenTarget() || mob.getSensing().hasLineOfSight(target));
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        mob.setAggressive(true);
        lastPathTarget = null;
        lastChaseTarget = null;
        nextPathAttempt = mob.tickCount + Math.floorMod(mob.getId(), 4);
    }

    @Override
    public void stop() {
        cancelWindup();
        mob.setAggressive(false);
        mob.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        int now = MinecraftServer.currentTick;
        if (committedTarget != null) {
            if (target != committedTarget || !canUse() || now > strikeAt + 1) {
                cancelWindup();
            } else if (now >= strikeAt) {
                resolveStrike(target);
            }
            return;
        }
        if (target == null || now < recoverUntil) {
            return;
        }

        mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        boolean inReach = mob.isWithinMeleeAttackRange(target);
        boolean canSee = mob.getSensing().hasLineOfSight(target);
        if (inReach && canSee && beginWindup(target)) {
            return;
        }

        if (!canSee && !followsUnseenTarget()) {
            return;
        }
        if (!inReach || !canSee) {
            chase(target);
            // Paths end at a block, which can be just out of reach. Walk the rest directly.
            if (canSee && mob.getNavigation().isDone() && mob.distanceToSqr(target) < CLOSE_IN_DISTANCE_SQR) {
                mob.getMoveControl().setWantedPosition(target.getX(), target.getY(), target.getZ(), speedModifier);
            }
        } else {
            mob.getNavigation().stop();
            lastPathTarget = null;
            Vec3 offset = MobSeparationHelper.separationOffset(mob, 1.0);
            if (offset.lengthSqr() >= 1.0E-6) {
                mob.getMoveControl().setWantedPosition(mob.getX() + offset.x, mob.getY(),
                        mob.getZ() + offset.z, speedModifier * 0.85);
            }
        }
    }

    /** The mobs of an encounter always know where their opponents are. */
    private boolean followsUnseenTarget() {
        return followingTargetEvenIfNotSeen || isEncounterMob() || mob instanceof AetherBaseMob base && base.getSquad() != null
                && base.getTarget() != null && base.getSquad().hasSeenRecently(base.getTarget());
    }

    private boolean isEncounterMob() {
        return mob instanceof AetherBaseMob base && base.isEncounterMob();
    }

    private boolean beginWindup(LivingEntity target) {
        if (!isEncounterMob() && target instanceof Player player && !PlayerCombatTracker.getInstance()
                .tryBeginWindup(player.getUUID(), mob.getUUID(), WINDUP_TICKS)) {
            return false;
        }

        committedTarget = target;
        attackDirection = horizontalDirectionTo(target);
        strikeAt = MinecraftServer.currentTick + WINDUP_TICKS;
        mob.getNavigation().stop();
        mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0);
        mob.lookAt(target, 180.0F, 180.0F);
        var entity = mob.getBukkitEntity();
        var cueLocation = entity.getLocation().add(0, mob.getEyeHeight() + 0.25, 0);
        boolean seen = false;
        for (var viewer : entity.getTrackedBy()) {
            if (viewer.canSee(entity) && viewer.getLocation().distanceSquared(cueLocation) <= 24 * 24
                    && (!(mob instanceof AetherBaseMob base) || QxlInstanceScope.canInteract(base, viewer))) {
                viewer.playSound(entity, Sound.ENTITY_PLAYER_ATTACK_NODAMAGE, 0.75F, 0.65F);
                seen = true;
            }
        }
        if (seen && mob instanceof AetherBaseMob base) Cues.flash(base);
        if (mob instanceof ModelledMob modelled) modelled.onAttackWindup();
        return true;
    }

    private void resolveStrike(LivingEntity target) {
        Vec3 direction = horizontalDirectionTo(target);
        boolean inArc = attackDirection.lengthSqr() == 0 || direction.lengthSqr() == 0
                || attackDirection.dot(direction) >= ATTACK_ARC_DOT;
        cancelWindup();
        mob.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        if (inArc && mob.isWithinMeleeAttackRange(target) && mob.getSensing().hasLineOfSight(target)
                && (!(mob instanceof AetherBaseMob base) || base.isValidCombatTarget(target))) {
            mob.doHurtTarget((ServerLevel) mob.level(), target);
            if (mob instanceof AetherBaseMob base) base.getTactics().onStrike();
        } else if (mob instanceof ModelledMob modelledMob) {
            modelledMob.playAttackAnimation();
        }
    }

    private void cancelWindup() {
        if (committedTarget == null) {
            return;
        }
        PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
        committedTarget = null;
        recoverUntil = MinecraftServer.currentTick + RECOVERY_TICKS;
        lastPathTarget = null;
    }

    private void chase(LivingEntity target) {
        var navigation = mob.getNavigation();
        Vec3 targetPosition = target.position();
        if (mob.tickCount < nextPathAttempt || (target == lastChaseTarget && !navigation.isDone()
                && !(mob instanceof AetherBaseMob zigzagging && zigzagging.getTactics().isZigzagging())
                && lastPathTarget != null && lastPathTarget.distanceToSqr(targetPosition) < 2.25)) {
            return;
        }

        Vec3 direction = horizontalDirectionTo(target);
        double stopAt = Math.max(0.1, MeleeReachUtil.approximateMeleeReach(mob, target) - MeleeReachUtil.CHASE_INSET_BLOCKS);
        Vec3 approach = targetPosition.subtract(direction.scale(stopAt));
        MobTactics tactics = mob instanceof AetherBaseMob base && base.usesTactics() ? base.getTactics() : null;
        // The point in front of the target can be on the wrong side of a wall
        if (tactics != null && tactics.isBlocked()) approach = targetPosition;
        Vec3 detour = tactics == null ? null : tactics.detour(target);
        if (detour != null) approach = detour;
        var path = navigation.createPath(approach.x, approach.y, approach.z, 0);
        // A detour says nothing about whether there is a way to the target
        if (tactics != null && detour == null) tactics.watch(path, target);
        boolean accepted = path != null && navigation.moveTo(path, tactics == null ? speedModifier : speedModifier * tactics.attackSpeed());
        if (accepted) {
            lastChaseTarget = target;
            lastPathTarget = targetPosition;
        }
        nextPathAttempt = mob.tickCount + (accepted ? 6 : 10) + Math.floorMod(mob.getId(), 6);
    }

    private Vec3 horizontalDirectionTo(LivingEntity target) {
        return new Vec3(target.getX() - mob.getX(), 0, target.getZ() - mob.getZ()).normalize();
    }
}
