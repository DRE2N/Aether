package de.erethon.aether.ai.goals;

import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Makes a hostile mob leave the light of a burning brazier, unless someone just attacked it. */
public final class LeaveBrazierLightGoal extends Goal {

    private static final double SPEED = 1.2;
    private static final int DISTANCE = 16;
    private static final int RETRY_TICKS = 20;

    private final AetherBaseMob mob;
    private int nextPathAttempt;

    public LeaveBrazierLightGoal(AetherBaseMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return mob.getShunnedLight() != null && !mob.wasJustProvoked() && !mob.shouldSuppressCombatGoalsFromBehavior();
    }

    @Override
    public void start() {
        mob.setAggressive(false);
        mob.getNavigation().stop();
        nextPathAttempt = mob.tickCount;
    }

    @Override
    public void tick() {
        Vec3 light = mob.getShunnedLight();
        if (light == null || mob.tickCount < nextPathAttempt || !mob.getNavigation().isDone()) {
            return;
        }
        nextPathAttempt = mob.tickCount + RETRY_TICKS;
        Vec3 away = DefaultRandomPos.getPosAway(mob, DISTANCE, 7, light);
        if (away == null || away.distanceToSqr(light) <= mob.distanceToSqr(light)) {
            // Random places never leave the mob's home, which may lie in the light itself.
            Vec3 direction = mob.position().subtract(light).multiply(1, 0, 1);
            direction = direction.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : direction.normalize();
            away = mob.position().add(direction.scale(DISTANCE));
        }
        mob.getNavigation().moveTo(away.x, away.y, away.z, SPEED);
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
    }
}
