package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Carries out what the squad wants from a mob, apart from attacking. */
public final class ManeuverGoal extends Goal {

    private static final double SAME_PLACE_SQR = 1.2 * 1.2;
    private static final double ARRIVED_SQR = 0.8 * 0.8;
    private static final double DIRECT_SQR = 3 * 3;
    private static final int PATH_PAUSE = 10;

    private final AetherBaseMob mob;
    private Vec3 heading;
    private int nextPath;

    public ManeuverGoal(AetherBaseMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return mob.getTactics().isManeuvering() && !mob.shouldSuppressCombatGoalsFromBehavior();
    }

    @Override
    public void start() {
        heading = null;
        nextPath = 0;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        Order order = mob.getTactics().order();
        if (order == null) return;
        LivingEntity target = mob.getTarget();
        if (target != null && order.duty() != Order.Duty.FLEE) mob.getLookControl().setLookAt(target, 30, 30);
        Vec3 place = order.place();
        if (place == null) {
            mob.getNavigation().stop();
            return;
        }
        double distance = mob.position().distanceToSqr(place);
        if (distance <= ARRIVED_SQR) return;
        // Small steps around an opponent look smoother without a new path each time
        if (!order.resolute() && distance <= DIRECT_SQR && Math.abs(place.y - mob.getY()) < 0.6) {
            mob.getNavigation().stop();
            heading = null;
            mob.getMoveControl().setWantedPosition(place.x, place.y, place.z, order.speed());
            return;
        }
        if (mob.tickCount < nextPath || heading != null && heading.distanceToSqr(place) <= SAME_PLACE_SQR && !mob.getNavigation().isDone()) return;
        heading = place;
        nextPath = mob.tickCount + PATH_PAUSE;
        mob.getNavigation().moveTo(place.x, place.y, place.z, 0, order.speed());
    }
}
