package de.erethon.aether.creature.boss;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

/** Lets a creature go after somebody. It only asks for another way if they have moved, and not in every tick. */
final class Pursuit {

    /** The further away they are, the less it matters where exactly they stand. */
    private static final double SLACK_PER_BLOCK = 0.125;
    private static final double LEAST_SLACK = 1;
    /** If there is no way, or it has ended too early, it looks for another one after so many ticks. */
    private static final int RETRY_TICKS = 3;

    private Vec3 asked;
    private int askedAt;

    void follow(@NotNull Mob mob, @NotNull net.minecraft.world.entity.LivingEntity prey, double speed) {
        PathNavigation navigation = mob.getNavigation();
        if (isDue(mob.tickCount, navigation.isDone(), mob.position(), prey.position())) navigation.moveTo(prey, speed);
        else navigation.setSpeedModifier(speed);
    }

    void walkTo(@NotNull Mob mob, double x, double y, double z, double speed) {
        PathNavigation navigation = mob.getNavigation();
        if (isDue(mob.tickCount, navigation.isDone(), mob.position(), new Vec3(x, y, z))) navigation.moveTo(x, y, z, speed);
        else navigation.setSpeedModifier(speed);
    }

    /**
     * @param stands whether it has no way to follow right now
     * @return whether it should ask for a way now, which counts as asked
     */
    boolean isDue(int tick, boolean stands, @NotNull Vec3 from, @NotNull Vec3 goal) {
        double slack = Math.max(LEAST_SLACK, from.distanceTo(goal) * SLACK_PER_BLOCK);
        boolean due = asked == null || asked.distanceToSqr(goal) > slack * slack || stands && tick - askedAt >= RETRY_TICKS;
        if (due) {
            asked = goal;
            askedAt = tick;
        }
        return due;
    }
}
