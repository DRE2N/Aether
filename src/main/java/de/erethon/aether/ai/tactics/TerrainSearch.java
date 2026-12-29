package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.function.ToDoubleFunction;

/** Finds places in the surroundings that suit what a mob is up to. */
public final class TerrainSearch {

    private static final int SAMPLES = 16;
    private static final int MAX_STEP_UP = 5;
    private static final int MAX_STEP_DOWN = 6;
    private static final int SEARCHES_PER_TICK = 3;
    private static final double GOLDEN_ANGLE = 2.399963229728653;
    /** The score of a place that is out of the question. */
    public static final double UNSUITABLE = Double.NEGATIVE_INFINITY;

    private static int tick;
    private static int searches;

    private TerrainSearch() {
    }

    /** Whether another search fits into this tick. A search without budget finds nothing. */
    public static boolean hasBudget() {
        return tick != MinecraftServer.currentTick || searches < SEARCHES_PER_TICK;
    }

    /** The place with the highest score among random ones in a ring around the center, or null. */
    public static @Nullable Vec3 best(AetherBaseMob mob, Vec3 center, double minRadius, double maxRadius, ToDoubleFunction<Vec3> score) {
        if (!hasBudget()) return null;
        if (tick != MinecraftServer.currentTick) {
            tick = MinecraftServer.currentTick;
            searches = 0;
        }
        searches++;

        double start = mob.getRandom().nextDouble() * Math.PI * 2;
        Vec3 best = null;
        double bestScore = UNSUITABLE;
        for (int i = 0; i < SAMPLES; i++) {
            double angle = start + i * GOLDEN_ANGLE;
            double radius = minRadius + (maxRadius - minRadius) * mob.getRandom().nextDouble();
            Vec3 place = standingPlace(mob, center.x + Math.cos(angle) * radius, center.y, center.z + Math.sin(angle) * radius);
            if (place == null) continue;
            double value = score.applyAsDouble(place);
            if (value > bestScore) {
                bestScore = value;
                best = place;
            }
        }
        return best;
    }

    /** Where the mob would stand in a column, close to the given height. */
    static @Nullable Vec3 standingPlace(AetherBaseMob mob, double x, double y, double z) {
        for (int offset = 0; offset <= MAX_STEP_DOWN; offset++) {
            Vec3 place = standingAt(mob, x, y - offset, z);
            if (place == null && offset > 0 && offset <= MAX_STEP_UP) place = standingAt(mob, x, y + offset, z);
            if (place != null) return place;
        }
        return null;
    }

    /** The position on the floor of a block if the mob has room there, otherwise null. */
    public static @Nullable Vec3 standingAt(AetherBaseMob mob, double x, double y, double z) {
        ServerLevel level = (ServerLevel) mob.level();
        BlockPos feet = BlockPos.containing(x, y, z);
        if (!level.isInValidBounds(feet) || !level.hasChunkAt(feet)) return null;
        double floor = level.getBlockFloorHeight(feet);
        if (!Double.isFinite(floor)) return null;
        Vec3 place = new Vec3(x, feet.getY() + floor, z);
        AABB bounds = mob.getBoundingBox().move(place.subtract(mob.position()));
        return level.noCollision(mob, bounds) && !level.containsAnyLiquid(bounds) ? place : null;
    }

    public static boolean isClear(AetherBaseMob mob, Vec3 from, Vec3 to) {
        return mob.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).getType() == HitResult.Type.MISS;
    }
}
