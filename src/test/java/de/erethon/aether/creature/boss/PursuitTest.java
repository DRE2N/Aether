package de.erethon.aether.creature.boss;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PursuitTest {

    private static final Vec3 HERE = Vec3.ZERO;

    private final Pursuit pursuit = new Pursuit();

    @Test
    void asksAtOnceAndThenOnlyIfTheyMove() {
        assertTrue(pursuit.isDue(0, true, HERE, new Vec3(6, 0, 0)));
        assertFalse(pursuit.isDue(1, false, HERE, new Vec3(6.9, 0, 0)));
        assertFalse(pursuit.isDue(200, false, HERE, new Vec3(6.9, 0, 0)));
        assertTrue(pursuit.isDue(201, false, HERE, new Vec3(7.1, 0, 0)));
        assertFalse(pursuit.isDue(202, false, HERE, new Vec3(6.5, 0, 0.1)));
    }

    @Test
    void doesNotMindSmallStepsFarAway() {
        assertTrue(pursuit.isDue(0, true, HERE, new Vec3(24, 0, 0)));
        assertFalse(pursuit.isDue(1, false, HERE, new Vec3(26.5, 0, 0)));
        assertTrue(pursuit.isDue(2, false, HERE, new Vec3(28, 0, 0)));
    }

    @Test
    void looksForAnotherWayAfterAMomentIfThereIsNone() {
        Vec3 goal = new Vec3(6, 0, 0);
        assertTrue(pursuit.isDue(10, true, HERE, goal));
        assertFalse(pursuit.isDue(11, true, HERE, goal));
        assertFalse(pursuit.isDue(12, true, HERE, goal));
        assertTrue(pursuit.isDue(13, true, HERE, goal));
        assertFalse(pursuit.isDue(14, true, HERE, goal));
    }
}
