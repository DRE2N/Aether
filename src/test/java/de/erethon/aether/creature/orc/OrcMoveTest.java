package de.erethon.aether.creature.orc;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrcMoveTest {

    @Test
    void thereIsTimeToStepAside() {
        assertTrue(OrcMove.LEAP.actsAt() - OrcMove.LEAP_AIMS_UNTIL >= 10);
        assertTrue(OrcMove.SLAM.actsAt() - OrcMove.SLAM_AIMS_UNTIL >= 10);
        assertTrue(OrcMove.SPIRIT.actsAt() - OrcMove.SPIRIT_AIMS_UNTIL >= 10);
    }

    @Test
    void nothingStopsAMoveThatHasAlreadyActed() {
        for (OrcMove move : OrcMove.values()) {
            assertTrue(move.interruptibleUntil() <= move.actsAt(), move.name());
            assertTrue(move.actsAt() < move.ticks() && move.rest() > move.ticks(), move.name());
        }
        assertTrue(OrcMove.LEAP.interruptibleUntil() <= OrcMove.LEAPS_AT);
    }

    @Test
    void theKindFollowsFromTheModel() {
        for (OrcKind kind : OrcKind.values()) assertEquals(kind, OrcKind.of(kind.model()));
        assertEquals(OrcKind.SHIELD, OrcKind.of(null));
        for (OrcMove move : OrcMove.values()) assertEquals(1, Arrays.stream(OrcKind.values()).filter(kind -> kind.moves().contains(move)).count(), move.name());
    }
}
