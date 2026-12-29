package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Walks to a place with a clear shot. The attack goals of archers wait for it. */
public final class FiringSpotGoal extends Goal {

    private static final double SPEED = 1.2;

    private final AetherBaseMob mob;
    private Vec3 spot;

    public FiringSpotGoal(AetherBaseMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return mob.getTactics().firingSpot() != null && !mob.getTactics().isManeuvering() && !mob.shouldSuppressCombatGoalsFromBehavior();
    }

    @Override
    public void start() {
        spot = null;
    }

    @Override
    public void tick() {
        Vec3 wanted = mob.getTactics().firingSpot();
        if (wanted == null) return;
        if (!wanted.equals(spot)) {
            spot = wanted;
            if (!mob.getNavigation().moveTo(spot.x, spot.y, spot.z, 0, SPEED)) mob.getTactics().leaveFiringSpot();
        } else if (mob.getNavigation().isDone()) {
            mob.getTactics().leaveFiringSpot();
        }
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
    }
}
