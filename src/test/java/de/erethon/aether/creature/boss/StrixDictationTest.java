package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.StrixSettings;
import de.erethon.aether.creature.boss.StrixDictationPlan.Swap;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class StrixDictationTest {

    private static final int DESKS = 6;
    private static final int STAND = StrixDictationOrder.STAND;
    private static final UUID ONE = new UUID(0, 1), TWO = new UUID(0, 2), THREE = new UUID(0, 3);

    private static StrixDictationOrder.Answer right(int desk) {
        return new StrixDictationOrder.Answer(desk, true);
    }

    private static StrixDictationOrder.Answer wrong(int desk) {
        return new StrixDictationOrder.Answer(desk, false);
    }

    /** @return the last answer within that time */
    private static StrixDictationOrder.Answer stand(StrixDictationOrder order, boolean turns, int ticks, Map<UUID, Integer> standing) {
        StrixDictationOrder.Answer last = null;
        for (int i = 0; i < ticks; i++) {
            StrixDictationOrder.Answer answer = order.tick(standing, turns);
            if (answer != null) last = answer;
        }
        return last;
    }

    @Test
    void theOrderHasToBeKept() {
        StrixDictationOrder order = new StrixDictationOrder(List.of(4, 1, 3), Map.of());
        assertNull(stand(order, false, STAND - 1, Map.of(ONE, 4)));
        assertEquals(right(4), stand(order, false, 1, Map.of(ONE, 4)));
        // Whoever stays there does nothing wrong.
        assertNull(stand(order, false, 100, Map.of(ONE, 4)));
        assertEquals(wrong(3), stand(order, false, STAND, Map.of(ONE, 4, TWO, 3)));
        assertEquals(0, order.done());
        stand(order, false, 1, Map.of());
        for (int desk : List.of(4, 1, 3)) assertEquals(right(desk), stand(order, false, STAND, Map.of(ONE, desk)));
        assertTrue(order.isComplete());
        assertNull(stand(order, false, 100, Map.of(ONE, 0)));
    }

    @Test
    void leavingStartsAgain() {
        StrixDictationOrder order = new StrixDictationOrder(List.of(0, 1), Map.of());
        stand(order, false, STAND - 1, Map.of(ONE, 0));
        // Nobody can finish what somebody else has begun.
        assertNull(stand(order, false, STAND - 1, Map.of(TWO, 0)));
        stand(order, false, 1, Map.of());
        assertNull(stand(order, false, STAND - 1, Map.of(ONE, 0)));
        assertEquals(0, order.done());
    }

    @Test
    void oneMistakeDoesNotCauseTheNext() {
        // Somebody already stands at a wrong desk when it begins.
        StrixDictationOrder order = new StrixDictationOrder(List.of(0, 1, 2), Map.of(ONE, 5));
        assertNull(stand(order, false, 200, Map.of(ONE, 5)));
        assertEquals(right(0), stand(order, false, STAND, Map.of(ONE, 5, TWO, 0)));
        // Now a third one is wrong while the others still stand at their desks.
        assertEquals(wrong(4), stand(order, false, STAND, Map.of(ONE, 5, TWO, 0, THREE, 4)));
        // The first desk counts at once, and the others are still excused.
        assertEquals(right(0), stand(order, false, 5 * STAND, Map.of(ONE, 5, TWO, 0, THREE, 4)));
        assertEquals(1, order.done());
    }

    @Test
    void nobodySetsTwoSignsInARow() {
        StrixDictationOrder order = new StrixDictationOrder(List.of(0, 1, 2, 3), Map.of());
        assertEquals(right(0), stand(order, true, STAND, Map.of(ONE, 0)));
        assertTrue(order.waits(ONE));
        assertFalse(order.waits(TWO));
        // Neither right nor wrong, however long they stand there.
        assertNull(stand(order, true, 100, Map.of(ONE, 1)));
        assertNull(stand(order, true, 100, Map.of(ONE, 3)));
        assertEquals(1, order.done());
        // Somebody else sets the next one, and whoever has waited at a wrong desk is not to blame for it.
        assertEquals(right(1), stand(order, true, STAND, Map.of(ONE, 3, TWO, 1)));
        assertFalse(order.waits(ONE));
        assertTrue(order.waits(TWO));
        assertNull(stand(order, true, 100, Map.of(ONE, 3, TWO, 1)));
        // If they have waited at the right one it counts at once.
        assertEquals(right(2), stand(order, true, STAND, Map.of(ONE, 2)));
        assertEquals(right(3), stand(order, true, STAND, Map.of(ONE, 2, TWO, 3)));
        assertTrue(order.isComplete());
    }

    @Test
    void whoeverStoodLongestHasSetIt() {
        StrixDictationOrder order = new StrixDictationOrder(List.of(0, 1), Map.of());
        stand(order, true, 5, Map.of(TWO, 0));
        stand(order, true, STAND - 5, Map.of(ONE, 0, TWO, 0));
        assertEquals(1, order.done());
        assertTrue(order.waits(TWO));
        assertFalse(order.waits(ONE));
    }

    @Test
    void aMistakeOrBeingAloneEndsTheWaiting() {
        StrixDictationOrder order = new StrixDictationOrder(List.of(0, 1, 2), Map.of());
        stand(order, true, STAND, Map.of(ONE, 0));
        assertEquals(wrong(5), stand(order, true, STAND, Map.of(TWO, 5)));
        assertFalse(order.waits(ONE));
        assertEquals(right(0), stand(order, true, STAND, Map.of(ONE, 0)));
        // The other one has fallen.
        assertEquals(right(1), stand(order, false, STAND, Map.of(ONE, 1)));
        assertFalse(order.waits(ONE));
        assertEquals(right(2), stand(order, false, STAND, Map.of(ONE, 2)));
    }

    @Test
    void laterRoundsAreLongerAndFaster() {
        for (int group = 1; group <= 4; group++) {
            for (int round = 0; round < 3; round++) {
                assertEquals(4 + round - (group == 1 ? 1 : 0), StrixDictationPlan.length(round, group));
                assertTrue(StrixDictationPlan.length(round, group) <= DESKS);
            }
            assertEquals(group > 1, StrixDictationPlan.takesTurns(group));
        }
        assertEquals(List.of(20, 18, 16), IntStream.range(0, 3).map(StrixDictationPlan::perSign).boxed().toList());
    }

    /** Walks through a round tick by tick: everybody runs to their next desk and waits beside it until it is their turn. */
    private static int play(List<Integer> desks, int group) {
        Location middle = new Location(null, 0, 0, 0);
        List<Location> circles = StrixHalls.PLACES.stream().map(angle -> StrixHalls.at(middle, angle, StrixDictation.CIRCLE_RADIUS)).toList();
        List<Location> players = IntStream.range(0, group).mapToObj(i -> middle.clone()).toList();
        StrixDictationOrder order = new StrixDictationOrder(desks, Map.of());
        for (int tick = 1; tick < 2000; tick++) {
            Map<UUID, Integer> standing = new HashMap<>();
            for (int i = 0; i < group; i++) {
                int step = order.done();
                while (step < desks.size() && step % group != i) step++;
                if (step >= desks.size()) continue;
                Location player = players.get(i), circle = circles.get(desks.get(step));
                org.bukkit.util.Vector way = circle.toVector().subtract(player.toVector());
                double left = way.length() - (step == order.done() ? 0 : StrixDictation.INSIDE + 0.8);
                if (left > 0.01) player.add(way.normalize().multiply(Math.min(StrixDictationPlan.SPEED, left)));
                for (int desk = 0; desk < DESKS; desk++) if (player.toVector().distance(circles.get(desk).toVector()) <= StrixDictation.INSIDE) standing.put(new UUID(0, i), desk);
            }
            StrixDictationOrder.Answer answer = order.tick(standing, group > 1);
            if (answer != null) assertTrue(answer.right());
            if (order.isComplete()) return tick;
        }
        return fail("never done");
    }

    @Test
    void aGroupWithoutMistakesNeedsItsShareOfTheTime() {
        double share = StrixSettings.of(null).dictation().needed();
        assertEquals(0.6, share, 1e-9);
        Random random = new Random(4);
        for (int group = 1; group <= 4; group++) {
            for (int round = 0; round < 3; round++) {
                for (int i = 0; i < 60; i++) {
                    List<Integer> places = new ArrayList<>(IntStream.range(0, DESKS).boxed().toList());
                    Collections.shuffle(places, random);
                    List<Integer> order = places.subList(0, StrixDictationPlan.length(round, group));
                    double time = StrixDictationPlan.needed(order, group) / share;
                    assertEquals(0.6, play(order, group) / time, 0.04, order + " for " + group);
                }
            }
        }
    }

    @Test
    void booksDoNotFlyStraightBack() {
        Random random = new Random(1);
        for (int i = 0; i < 2000; i++) {
            List<Swap> swaps = StrixDictationPlan.swaps(DESKS, random);
            assertEquals(3, swaps.size());
            for (int k = 0; k < swaps.size(); k++) {
                Swap swap = swaps.get(k);
                assertTrue(swap.first() != swap.second() && Math.max(swap.first(), swap.second()) < DESKS && Math.min(swap.first(), swap.second()) >= 0);
                if (k > 0) assertFalse(swap.isSame(swaps.get(k - 1)));
            }
        }
    }

    @Test
    void booksFlyPastEachOther() {
        Location middle = new Location(null, 0, 0, 0);
        for (int first = 0; first < DESKS; first++) {
            for (int second = 0; second < first; second++) {
                Location one = StrixHalls.at(middle, StrixHalls.PLACES.get(first), StrixHalls.PLACE_RADIUS), other = StrixHalls.at(middle, StrixHalls.PLACES.get(second), StrixHalls.PLACE_RADIUS);
                double closest = Double.MAX_VALUE, highest = 0;
                for (int tick = 0; tick <= StrixDictation.SWAP_TICKS; tick++) {
                    double share = (double) tick / StrixDictation.SWAP_TICKS;
                    Location there = StrixDictationPlan.flight(one, other, share, 5, 2.6), back = StrixDictationPlan.flight(other, one, share, 5, 2.6);
                    closest = Math.min(closest, there.toVector().distance(back.toVector()));
                    highest = Math.max(highest, there.getY());
                }
                assertTrue(closest > 4, "books hit each other: " + closest);
                assertEquals(5, highest, 0.1);
                Location landed = StrixDictationPlan.flight(one, other, 1, 5, 2.6);
                assertEquals(0, landed.toVector().distance(other.toVector()), 1e-6);
                assertEquals(0, Math.IEEEremainder(landed.getYaw() - other.getYaw(), 360), 1e-3);
            }
        }
        assertEquals(18, StrixDictation.SWAP_TICKS);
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
        assertEquals(DESKS, StrixDictationSigns.Sign.values().length);
        assertEquals(StrixHalls.PLACES.size(), DESKS);
    }

    @Test
    void inkDoesNotLieStillForLong() {
        assertTrue(StrixDictation.DROP_TICKS <= 34 && StrixDictation.DROP_TICKS >= 10);
    }
}
