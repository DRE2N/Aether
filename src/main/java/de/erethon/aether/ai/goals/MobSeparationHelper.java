package de.erethon.aether.ai.goals;

import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public final class MobSeparationHelper {
    private MobSeparationHelper() {}

    public static Vec3 separationOffset(Mob mob, double distance) {
        return mob instanceof AetherBaseMob base ? CombatPerception.steering(base, distance) : Vec3.ZERO;
    }
}
