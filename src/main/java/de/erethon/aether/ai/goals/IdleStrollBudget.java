package de.erethon.aether.ai.goals;

import de.erethon.aether.creature.AetherBaseMob;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.SectionPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.phys.Vec3;

/** Limit spontaneous destination searches in crowds. Vanilla checks its random interval before getPosition. */
public final class IdleStrollBudget {
    private static final LongOpenHashSet occupied = new LongOpenHashSet();
    private static int tick;

    private IdleStrollBudget() {}

    private static boolean reserve(PathfinderMob mob) {
        // GoalSelector arbitrates MOVE. A retained target alone does not mean a combat goal can move.
        int now = MinecraftServer.currentTick;
        if (tick != now) {
            occupied.clear();
            tick = now;
        }
        return occupied.add(SectionPos.asLong(mob.blockPosition()));
    }

    /** The mobs of an encounter do not wander off while they have an opponent. */
    private static boolean isFighting(PathfinderMob mob) {
        return mob instanceof AetherBaseMob base && base.isEncounterMob() && base.getTarget() != null;
    }

    /** Hostile mobs do not stroll into the light of a burning brazier. */
    private static Vec3 unlit(PathfinderMob mob, Vec3 position) {
        return position != null && mob instanceof AetherBaseMob base && base.shunsLightAt(position) ? null : position;
    }

    public static RandomStrollGoal stroll(PathfinderMob mob, double speed, int interval, boolean checkIdle) {
        return new RandomStrollGoal(mob, speed, interval, checkIdle) {
            @Override
            protected Vec3 getPosition() {
                return forceTrigger || !isFighting(this.mob) && reserve(this.mob) ? unlit(this.mob, super.getPosition()) : null;
            }
        };
    }

    public static RandomStrollGoal avoidWater(PathfinderMob mob, double speed, float probability) {
        return new WaterAvoidingRandomStrollGoal(mob, speed, probability) {
            @Override
            protected Vec3 getPosition() {
                return forceTrigger || !isFighting(this.mob) && reserve(this.mob) ? unlit(this.mob, super.getPosition()) : null;
            }
        };
    }
}
