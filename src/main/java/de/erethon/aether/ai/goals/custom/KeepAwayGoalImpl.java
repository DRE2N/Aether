package de.erethon.aether.ai.goals.custom;

import de.erethon.aether.ai.tactics.TerrainSearch;
import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Stays where it can throw something at its opponent, but not where they can reach it. */
public final class KeepAwayGoalImpl extends Goal {

    private static final double RETREAT_SPEED = 1.25;
    private static final int RETREAT_PAUSE = 50;
    private static final int PATH_PAUSE = 10;

    private final AetherBaseMob mob;
    private final double closest;
    private final double farthest;
    private boolean retreating;
    private int nextRetreat;
    private int nextPath;

    /**
     * @param closest  it retreats from whoever is closer than that
     * @param farthest it follows whoever is farther away
     */
    public KeepAwayGoalImpl(AetherBaseMob mob, double closest, double farthest) {
        this.mob = mob;
        this.closest = closest;
        this.farthest = farthest;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        return target != null && target.isAlive() && mob.getTactics().firingSpot() == null && !mob.getTactics().isManeuvering() && !mob.shouldSuppressCombatGoalsFromBehavior();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        mob.setAggressive(true);
        retreating = false;
        nextPath = 0;
    }

    @Override
    public void stop() {
        mob.setAggressive(false);
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) return;
        int now = mob.tickCount;
        double distance = mob.distanceTo(target);
        if (retreating && mob.getNavigation().isDone()) retreating = false;
        if (retreating) return;
        mob.lookAt(target, 30, 30);
        if (distance < closest && now >= nextRetreat && TerrainSearch.hasBudget()) {
            nextRetreat = now + RETREAT_PAUSE;
            Vec3 place = retreat(target, distance);
            if (place != null) retreating = mob.getNavigation().moveTo(place.x, place.y, place.z, 0, RETREAT_SPEED);
            if (retreating) return;
        }
        if (distance <= farthest && mob.getSensing().hasLineOfSight(target)) {
            mob.getNavigation().stop();
        } else if (now >= nextPath) {
            nextPath = now + PATH_PAUSE;
            mob.getNavigation().moveTo(target, 1);
        }
    }

    private Vec3 retreat(LivingEntity target, double current) {
        Vec3 away = mob.position().subtract(target.position()).multiply(1, 0, 1);
        Vec3 center = mob.position().add(away.lengthSqr() < 0.01 ? Vec3.ZERO : away.normalize().scale(4));
        return TerrainSearch.best(mob, center, 1, 6, place -> {
            double distance = place.distanceTo(target.position());
            if (!mob.mayGoTo(place) || distance < current + 2) return TerrainSearch.UNSUITABLE;
            return Math.min(distance, 10) + (TerrainSearch.isClear(mob, place.add(0, mob.getEyeHeight(), 0), target.getEyePosition()) ? 4 : 0);
        });
    }
}
