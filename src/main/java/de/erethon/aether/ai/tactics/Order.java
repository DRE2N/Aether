package de.erethon.aether.ai.tactics;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * What the squad wants a member to do.
 *
 * @param place    where to go, or null to stay
 * @param resolute whether the mob sticks to it even if an opponent comes within reach
 */
record Order(Duty duty, @Nullable Vec3 place, double speed, boolean resolute) {

    enum Duty { ATTACK, RUSH, CIRCLE, INTERCEPT, HOLD_LINE, FLANK, BAIT, AMBUSH, REGROUP, FLEE, FALTER }

    static final Order ATTACK = new Order(Duty.ATTACK, null, 1, false);
    static final Order RUSH = new Order(Duty.RUSH, null, 1.3, false);
    static final Order FALTER = new Order(Duty.FALTER, null, 1, true);

    boolean attacks() {
        return duty == Duty.ATTACK || duty == Duty.RUSH;
    }
}
