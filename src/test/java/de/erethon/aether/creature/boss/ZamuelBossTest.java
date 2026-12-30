package de.erethon.aether.creature.boss;

import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZamuelBossTest {

    @Test
    void theSwordCoversTheFrontOnly() {
        Strike slash = ZamuelMoves.ZAMUEL.move("slash").strikes().getFirst();
        assertTrue(slash.hits(3, 0));
        assertTrue(slash.hits(0.5, 3));
        assertFalse(slash.hits(-2, 0));
        assertFalse(slash.hits(4.5, 0));
    }

    @Test
    void theShieldBlowGoesAllAround() {
        Strike quake = ZamuelMoves.ZAMUEL.move("quake").strikes().getFirst();
        assertTrue(quake.hits(-6, 0));
        assertTrue(quake.hits(0, 6));
        assertFalse(quake.hits(5, 5));
    }

    @Test
    void theChargeGetsFasterUpToItsLimit() {
        assertEquals(0.18, ZamuelMoves.speed(16), 1e-9);
        assertEquals(0.25, ZamuelMoves.speed(26), 1e-9);
        assertEquals(0.5, ZamuelMoves.speed(86), 1e-9);
    }

    @Test
    void theShieldHitsInFrontOfHim() {
        assertTrue(ZamuelMoves.rams(1.4, -1.2, 0));
        assertFalse(ZamuelMoves.rams(1.7, 0, 0));
        assertFalse(ZamuelMoves.rams(-1, 0, 0));
        assertFalse(ZamuelMoves.rams(1, 1.5, 0));
        assertFalse(ZamuelMoves.rams(1, 0, 3));
    }

    @Test
    void theLongerHeRunsTheFartherPlayersFly() {
        assertEquals(7, ZamuelMoves.pushDistance(0), 1e-9);
        assertEquals(11, ZamuelMoves.pushDistance(7), 1e-9);
        assertEquals(15, ZamuelMoves.pushDistance(30), 1e-9);
        for (double distance : new double[]{7, 11, 15}) assertEquals(distance, fly(ZamuelMoves.pushSpeed(distance), 0, 0), 0.01);
    }

    @Test
    void whoSprintsAgainstItStillFliesFiveBlocks() {
        assertTrue(fly(ZamuelMoves.pushSpeed(ZamuelMoves.pushDistance(0)), 0.1274, 0.0255) >= 5);
    }

    /**
     * The way of a player who stands on the ground until they are there again.
     *
     * @param onGround what they run against it in the first tick, in blocks per tick
     * @param inAir    the same in every tick after that
     */
    private static double fly(double speed, double onGround, double inAir) {
        double x = 0, y = 0, vx = speed - onGround, vy = 0.42;
        for (int tick = 0; tick < 100; tick++) {
            x += vx;
            y += vy;
            if (y <= 0) break;
            // The ground slows them down as well in the tick in which they leave it.
            vx = vx * (tick == 0 ? 0.6 * 0.91 : 0.91) - inAir;
            vy = (vy - 0.08) * 0.98;
        }
        return x;
    }

    @Test
    void theLaneEndsAtTheEdge() {
        assertEquals(10.5, ZamuelMoves.toEdge(0, 0, 1, 0, ZamuelMoves.ARENA), 1e-9);
        assertEquals(20.5, ZamuelMoves.toEdge(-10, 0, 1, 0, ZamuelMoves.ARENA), 1e-9);
        assertEquals(0.5, ZamuelMoves.toEdge(10, 0, 1, 0, ZamuelMoves.ARENA), 1e-9);
        assertEquals(0, ZamuelMoves.toEdge(12, 0, 0, 1, ZamuelMoves.ARENA), 1e-9);
    }

    @Test
    void fastProjectilesDoNotSkipTheDome() {
        Vector center = new Vector();
        assertEquals(1.0 / 3, ReflectingDome.contact(center, 5, new Vector(6, 0, 0), new Vector(-3, 0, 0)), 1e-9);
        // It would be on the other side after this step.
        assertTrue(ReflectingDome.contact(center, 5, new Vector(6, 0, 4.9), new Vector(-12, 0, 0)) >= 0);
        assertEquals(-1, ReflectingDome.contact(center, 5, new Vector(9, 0, 0), new Vector(-3, 0, 0)), 1e-9);
        assertEquals(-1, ReflectingDome.contact(center, 5, new Vector(6, 0, 0), new Vector(3, 0, 0)), 1e-9);
        assertEquals(-1, ReflectingDome.contact(center, 5, new Vector(6, 6, 0), new Vector(-3, 0, 0)), 1e-9);
        assertEquals(0, ReflectingDome.contact(center, 5, new Vector(2, 1, 0), new Vector(1, 0, 0)), 1e-9);
    }

    @Test
    void whatComesBackIsCapped() {
        assertEquals(12, ReflectingDome.reflected(12, 100, 0.25), 1e-9);
        assertEquals(25, ReflectingDome.reflected(400, 100, 0.25), 1e-9);
        assertEquals(10, ReflectingDome.reflected(0, 100, 0.25), 1e-9);
    }
}
