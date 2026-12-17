package de.erethon.aether.ai.goals;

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

    public static RandomStrollGoal stroll(PathfinderMob mob, double speed, int interval, boolean checkIdle) {
        return new RandomStrollGoal(mob, speed, interval, checkIdle) {
            @Override
            protected Vec3 getPosition() {
                return forceTrigger || reserve(this.mob) ? super.getPosition() : null;
            }
        };
    }

    public static RandomStrollGoal avoidWater(PathfinderMob mob, double speed, float probability) {
        return new WaterAvoidingRandomStrollGoal(mob, speed, probability) {
            @Override
            protected Vec3 getPosition() {
                return forceTrigger || reserve(this.mob) ? super.getPosition() : null;
            }
        };
    }
}
