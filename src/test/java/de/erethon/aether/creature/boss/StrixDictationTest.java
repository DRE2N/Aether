package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.StrixSettings;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class StrixDictationTest {

    private static final int DESKS = 6;
    private static final double SPRINT = 5.6;

    private static boolean[] at(int... desks) {
        boolean[] occupied = new boolean[DESKS];
        for (int desk : desks) occupied[desk] = true;
        return occupied;
    }

    /** @return the last answer within that time */
    private static StrixDictationOrder.Answer stand(StrixDictationOrder order, int ticks, int... desks) {
        StrixDictationOrder.Answer last = null;
        for (int i = 0; i < ticks; i++) {
            StrixDictationOrder.Answer answer = order.tick(at(desks));
            if (answer != null) last = answer;
        }
        return last;
    }

    @Test
    void theOrderHasToBeKept() {
        StrixDictationOrder order = new StrixDictationOrder(List.of(4, 1, 3), at());
        assertNull(stand(order, StrixDictationOrder.STAND - 1, 4));
        assertEquals(new StrixDictationOrder.Answer(4, true), stand(order, 1, 4));
        // Whoever stays there does nothing wrong.
        assertNull(stand(order, 100, 4));
        assertEquals(new StrixDictationOrder.Answer(3, false), stand(order, StrixDictationOrder.STAND, 4, 3));
        assertEquals(0, order.done());
        stand(order, 1);
        for (int desk : List.of(4, 1, 3)) assertEquals(new StrixDictationOrder.Answer(desk, true), stand(order, StrixDictationOrder.STAND, desk));
        assertTrue(order.isComplete());
        assertNull(stand(order, 100, 0));
    }

    @Test
    void leavingStartsAgain() {
        StrixDictationOrder order = new StrixDictationOrder(List.of(0, 1), at());
        stand(order, StrixDictationOrder.STAND - 1, 0);
        stand(order, 1);
        assertNull(stand(order, StrixDictationOrder.STAND - 1, 0));
        assertEquals(0, order.done());
    }

    @Test
    void oneMistakeDoesNotCauseTheNext() {
        // Somebody already stands at a wrong desk when it begins.
        StrixDictationOrder order = new StrixDictationOrder(List.of(0, 1, 2), at(5));
        assertNull(stand(order, 200, 5));
        assertEquals(new StrixDictationOrder.Answer(0, true), stand(order, StrixDictationOrder.STAND, 5, 0));
        assertEquals(new StrixDictationOrder.Answer(1, true), stand(order, StrixDictationOrder.STAND, 5, 0, 1));
        // Now a third one is wrong while the others still stand at their desks.
        assertEquals(new StrixDictationOrder.Answer(4, false), stand(order, StrixDictationOrder.STAND, 5, 0, 1, 4));
        // The first desk counts at once, and the second as soon as it is its turn.
        assertEquals(new StrixDictationOrder.Answer(0, true), stand(order, StrixDictationOrder.STAND, 5, 0, 1, 4));
        assertEquals(new StrixDictationOrder.Answer(1, true), stand(order, StrixDictationOrder.STAND, 5, 0, 1, 4));
        assertEquals(2, order.done());
    }

    @Test
    void thereIsTimeToRunToEveryDesk() {
        StrixSettings.Dictation usual = StrixSettings.of(null).dictation();
        for (int group = 1; group <= 4; group++) {
            for (int round = 0; round < 3; round++) {
                int signs = StrixDictation.length(round, group);
                assertTrue(signs >= 2 && signs < DESKS);
                double seconds = StrixDictation.time(round, group, usual.firstTicks(), usual.moreTicks(), usual.aloneMoreTicks()) / 20.0;
                // Somebody alone runs from the middle and then always to the other side of the hall.
                if (group == 1) assertTrue(seconds >= (15 + (signs - 1) * 30) / SPRINT + signs + 3, "round " + round + " only has " + seconds);
            }
        }
        assertEquals(400, StrixDictation.time(0, 4, 400, 80, 200));
        assertEquals(400, StrixDictation.time(0, 9, 400, 80, 200));
        assertEquals(760, StrixDictation.time(2, 1, 400, 80, 200));
    }

    @Test
    void everySignHasItsOwnTone() {
        Set<Object> tones = new HashSet<>(), pitches = new HashSet<>();
        for (StrixDictationSigns.Sign sign : StrixDictationSigns.Sign.values()) {
            tones.add(sign.tone());
            pitches.add(sign.pitch());
        }
        assertEquals(DESKS, tones.size());
        assertEquals(DESKS, pitches.size());
        assertEquals(DESKS, Arrays.stream(StrixDictationSigns.Sign.values()).count());
        assertEquals(StrixHalls.PLACES.size(), DESKS);
    }

    @Test
    void inkDoesNotLieStillForLong() {
        assertTrue(StrixDictation.DROP_TICKS <= 34 && StrixDictation.DROP_TICKS >= 10);
    }
}
