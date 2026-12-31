package de.erethon.aether.creature.hellhound;

import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HellhoundMoveTest {

    private static final int BEGINS = HellhoundMove.BREATH.actsAt();
    private static final int ENDS = HellhoundMove.BREATH_ENDS;

    @Test
    void theFireGoesFromItsRightToItsLeft() {
        assertTrue(HellhoundMove.burns(BEGINS, 3, 1.5, 5));
        assertFalse(HellhoundMove.burns(BEGINS, 3, -1.5, 5));
        assertFalse(HellhoundMove.burns(ENDS, 3, 1.5, 5));
        assertTrue(HellhoundMove.burns(ENDS, 3, -1.5, 5));
        assertEquals(0, HellhoundMove.headAt((BEGINS + ENDS) / 2), 1e-9);
    }

    @Test
    void theFireReachesTheWholeAreaThatWasShownAndNothingElse() {
        double half = HellhoundMove.breathAngle() / 2;
        for (double angle = -half + 0.5; angle < half; angle += 0.5) assertTrue(everBurns(angle, 4), "not at " + angle);
        assertFalse(everBurns(half + 1, 4));
        assertFalse(everBurns(-half - 1, 4));
        assertFalse(everBurns(180, 1));
        assertFalse(everBurns(0, 5.1));
    }

    @Test
    void thereIsTimeToStepAsideBeforeItLands() {
        assertTrue(HellhoundMove.LANDS_AT - HellhoundMove.POUNCE_AIMS_UNTIL >= 12);
        assertEquals(HellhoundMove.LANDS_AT, HellhoundMove.POUNCE.actsAt());
        for (HellhoundMove move : HellhoundMove.values()) assertTrue(move.actsAt() < move.ticks() && move.rest() > move.ticks());
    }

    @Test
    void theKindFollowsFromTheModel() {
        for (HellhoundKind kind : HellhoundKind.values()) {
            assertEquals(kind, HellhoundKind.of(kind.model()));
            assertTrue(kind.mouth() < kind.reach());
        }
        assertEquals(HellhoundKind.GAUNT, HellhoundKind.of(null));
    }

    private static boolean everBurns(double angle, double away) {
        double radians = Math.toRadians(angle);
        return IntStream.rangeClosed(BEGINS, ENDS).anyMatch(tick -> HellhoundMove.burns(tick, Math.cos(radians) * away, Math.sin(radians) * away, 5));
    }
}
