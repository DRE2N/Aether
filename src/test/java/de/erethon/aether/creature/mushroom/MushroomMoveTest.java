package de.erethon.aether.creature.mushroom;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MushroomMoveTest {

    private static final double PLAYER = 0.6;

    @Test
    void theThreadsHitTheAreaThatWasShown() {
        assertTrue(MushroomMove.lashes(1, 0, PLAYER, 1));
        assertTrue(MushroomMove.lashes(MushroomMove.LASH_REACH, 0.6, PLAYER, 1));
        assertFalse(MushroomMove.lashes(-1, 0, PLAYER, 1));
        assertFalse(MushroomMove.lashes(MushroomMove.LASH_REACH + 0.5, 0, PLAYER, 1));
        assertFalse(MushroomMove.lashes(2, 1, PLAYER, 1));
        assertFalse(MushroomMove.lashes(2, -1, PLAYER, 1));
        assertTrue(MushroomMove.lashes(MushroomMove.LASH_REACH + 0.5, 0, PLAYER, 1.15));
    }

    @Test
    void thereIsTimeToStepAside() {
        assertTrue(MushroomMove.LASH.actsAt() - MushroomMove.LASH_AIMS_UNTIL >= 6);
        assertTrue(MushroomMove.ROOTS.actsAt() - MushroomMove.ROOTS_AIM_UNTIL >= 8);
        assertTrue(MushroomMove.THROW.actsAt() - MushroomMove.THROW_AIMS_UNTIL + MushroomMove.SHORTEST_FLIGHT >= 12);
        for (MushroomMove move : MushroomMove.values()) {
            assertTrue(move.actsAt() < move.ticks() && move.rest() > move.ticks() && move.interruptibleUntil() <= move.ticks());
        }
    }

    @Test
    void thePodLandsWhereItWasThrownAt() {
        assertEquals(0, MushroomMove.arc(0, 3), 1e-9);
        assertEquals(3, MushroomMove.arc(0.5, 3), 1e-9);
        assertEquals(0, MushroomMove.arc(1, 3), 1e-9);
        assertEquals(MushroomMove.SHORTEST_FLIGHT, MushroomMove.flight(1));
        assertEquals(MushroomMove.LONGEST_FLIGHT, MushroomMove.flight(30));
        assertTrue(MushroomMove.flight(8) < MushroomMove.flight(12));
    }
}
