package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.boss.StrixScalesPuzzle.Riddle;
import de.erethon.aether.creature.boss.StrixScalesPuzzle.Weight;
import de.erethon.aether.creature.boss.StrixScalesTime.Load;
import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static de.erethon.aether.creature.boss.StrixScalesPuzzle.*;
import static org.junit.jupiter.api.Assertions.*;

class StrixScalesTest {

    private static final int TIMES = 1500;
    private final Random random = new Random(5);

    private interface Check {
        void accept(int round, int group, Riddle riddle, String what);
    }

    private void forAll(int times, Check check) {
        for (int group = 1; group <= 4; group++) {
            for (int round = 0; round < 3; round++) {
                for (int i = 0; i < times; i++) {
                    Riddle riddle = create(round, group, random);
                    check.accept(round, group, riddle, riddle + " for " + group + " in round " + round);
                }
            }
        }
    }

    private static List<Integer> pips(Riddle riddle, boolean left) {
        return riddle.weights().stream().filter(weight -> weight.left() == left).map(Weight::pips).toList();
    }

    @Test
    void everyRoundCanBeSolvedByWhoeverIsThere() {
        forAll(TIMES, (round, group, riddle, what) -> {
            int fewest = fewest(riddle, group);
            assertTrue(fewest <= MOST_CARRIES * group, what);
            // Standing somewhere is never enough, and in the first round neither is a single weight.
            assertTrue(fewest >= (round == LAST_ROUND ? 1 : 2), what);
            assertTrue(riddle.floor().size() > fewest, what);
            assertTrue(Collections.frequency(riddle.floor(), 1) >= 2, what);
            assertEquals(round == 1, riddle.burden() > 1, what);
            assertEquals(round == LAST_ROUND, riddle.veiled() >= 0, what);
            assertTrue(riddle.veiled() < riddle.weights().size(), what);
            assertNotEquals(0, riddle.difference(), what);
            for (boolean left : List.of(true, false)) assertTrue(!pips(riddle, left).isEmpty() && pips(riddle, left).size() <= MOST_ON_PAN, what);
            for (Weight weight : riddle.weights()) assertTrue(weight.pips() >= 1 && weight.pips() <= MOST_PIPS, what);
            for (int pips : riddle.floor()) assertTrue(pips >= 1 && pips <= MOST_PIPS, what);
        });
    }

    /** Tries everything instead of counting cleverly. */
    private static int byHand(int difference, List<Integer> floor, int[] players) {
        int best = NEVER;
        for (int way = 0; way < Math.pow(3, floor.size() + players.length); way++) {
            int sum = difference, carried = 0, rest = way;
            for (int i = 0; i < floor.size() + players.length; i++, rest /= 3) {
                int side = rest % 3 - 1;
                sum += side * (i < floor.size() ? floor.get(i) : players[i - floor.size()]);
                if (i < floor.size() && side != 0) carried++;
            }
            if (sum == 0) best = Math.min(best, carried);
        }
        return best;
    }

    @Test
    void theFewestWeightsAreReallyTheFewest() {
        for (int i = 0; i < 150; i++) {
            List<Integer> floor = random.ints(random.nextInt(6), 1, 5).boxed().toList();
            int[] players = players(1 + random.nextInt(3), 1 + random.nextInt(3));
            int difference = random.nextInt(-14, 15);
            assertEquals(byHand(difference, floor, players), fewest(difference, floor, players), difference + " with " + floor);
        }
    }

    @Test
    void theLargestFirstIsNotAlwaysRight() {
        for (int group = 1; group <= 4; group++) {
            for (int round = 0; round < 3; round++) {
                int traps = 0;
                for (int i = 0; i < 400; i++) if (isTrap(create(round, group, random), group)) traps++;
                assertTrue(traps > 100, "only " + traps + " of 400 for " + group + " in round " + round);
            }
        }
        // 4 and 3 lead past it: 6 needs 4 and 2, or 3 and 3.
        assertTrue(isTrap(new Riddle(List.of(new Weight(true, 4), new Weight(true, 4), new Weight(false, 2)), List.of(4, 4, 3, 1, 1), 1, -1), 1));
        assertFalse(isTrap(new Riddle(List.of(new Weight(true, 4), new Weight(false, 1)), List.of(1, 1, 1, 1, 2), 1, -1), 1));
    }

    /** Carries as few weights as possible until everybody only has to stand right. */
    private static int solve(List<Weight> on, List<Integer> floor, int[] players) {
        int carried = 0;
        for (int fewest; (fewest = fewest(sum(on), floor, players)) > 0; carried++) {
            assertNotEquals(NEVER, fewest);
            boolean found = false;
            for (int i = 0; i < floor.size() && !found; i++) {
                List<Integer> rest = new ArrayList<>(floor);
                rest.remove(i);
                for (boolean left : new boolean[]{true, false}) {
                    Weight weight = new Weight(left, floor.get(i));
                    if (found || fewest(sum(on) + weight.difference(), rest, players) != fewest - 1) continue;
                    on.add(weight);
                    found = true;
                }
                if (found) floor.remove(i);
            }
            assertTrue(found);
        }
        return carried;
    }

    private static int sum(List<Weight> weights) {
        return weights.stream().mapToInt(Weight::difference).sum();
    }

    @Test
    void theLastWeightCanStillBeLevelled() {
        for (int group = 1; group <= 4; group++) {
            int once = 0;
            for (int i = 0; i < TIMES; i++) {
                Riddle riddle = create(LAST_ROUND, group, random);
                int[] players = players(group, riddle.burden());
                List<Weight> on = new ArrayList<>(riddle.weights());
                List<Integer> floor = new ArrayList<>(riddle.floor());
                int carried = solve(on, floor, players), now = sum(on);
                Weight last = last(players, sum(on), now, floor, MOST_CARRIES * group - carried, random);
                on.add(last);
                assertNotEquals(now, sum(on), "it has to tilt again");
                int more = solve(on, floor, players);
                assertTrue(more <= 1, riddle + " for " + group + " needs " + more + " more after " + last);
                assertTrue(carried + more <= MOST_CARRIES * group, riddle + " for " + group);
                once += more;
            }
            assertTrue(once > TIMES / 10, "hardly ever has to be carried again: " + once + " for " + group);
        }
    }

    /** The time is nearly up and they are not done. */
    @Test
    void theLastWeightDoesNotMakeItWorseForThoseWhoAreLate() {
        for (int group = 1; group <= 4; group++) {
            for (int i = 0; i < TIMES; i++) {
                Riddle riddle = create(LAST_ROUND, group, random);
                int[] players = players(group, riddle.burden());
                int before = fewest(riddle, group);
                Weight last = last(players, riddle.difference(), 0, riddle.floor(), MOST_CARRIES * group, random);
                int after = fewest(riddle.difference() + last.difference(), riddle.floor(), players);
                assertTrue(after <= before && after >= 1, riddle + " for " + group + " after " + last);
            }
        }
    }

    @Test
    void whoeverIsLeftCanStillSolveIt() {
        for (int before = 2; before <= 4; before++) {
            for (int after = 1; after < before; after++) {
                for (int round = 0; round < 3; round++) {
                    for (int i = 0; i < TIMES / 3; i++) {
                        Riddle riddle = create(round, before, random);
                        // The one with the burden may be the one who has fallen.
                        int[] players = players(after, random.nextBoolean() ? riddle.burden() : 1);
                        List<Weight> on = new ArrayList<>(riddle.weights());
                        List<Integer> floor = new ArrayList<>(riddle.floor());
                        // They have already done something, and not always the right thing.
                        for (int k = random.nextInt(4); k > 0; k--) on.add(new Weight(random.nextInt(4) == 0 == sum(on) > 0, floor.remove(random.nextInt(floor.size()))));
                        int thrown = 0;
                        for (Weight weight; (weight = mend(players, sum(on), floor, MOST_CARRIES * after)) != null; thrown++) {
                            on.add(weight);
                            assertTrue(thrown < 6, "she throws and throws");
                        }
                        assertTrue(fewest(sum(on), floor, players) <= MOST_CARRIES * after);
                        int carried = solve(on, floor, players);
                        if (round != LAST_ROUND) continue;
                        on.add(last(players, sum(on), sum(on), floor, MOST_CARRIES * after - carried, random));
                        assertTrue(carried + solve(on, floor, players) <= MOST_CARRIES * after, riddle + " for " + after + " instead of " + before);
                    }
                }
            }
        }
    }

    @Test
    void whoeverCanSolveItGetsNoHelp() {
        forAll(200, (round, group, riddle, what) -> assertNull(mend(players(group, riddle.burden()), riddle.difference(), riddle.floor(), MOST_CARRIES * group), what));
    }

    @Test
    void riddlesDiffer() {
        Set<Riddle> riddles = new HashSet<>();
        for (int i = 0; i < 200; i++) riddles.add(create(1, 4, random));
        assertTrue(riddles.size() > 150, "only " + riddles.size());
    }

    // -- Time

    private List<Load> lay(List<Integer> floor) {
        List<Integer> places = new ArrayList<>(StrixScalesFloor.PLACES);
        Collections.shuffle(places, random);
        List<Load> loads = new ArrayList<>();
        for (int i = 0; i < floor.size(); i++) {
            Location place = StrixHalls.at(new Location(null, 0, 0, 0), places.get(i), StrixScalesFloor.RADIUS);
            loads.add(new Load(place.getX(), place.getZ(), floor.get(i)));
        }
        return loads;
    }

    @Test
    void everyRoundHasATimeThatFits() {
        forAll(25, (round, group, riddle, what) -> {
            double seconds = StrixScalesTime.needed(riddle.difference(), lay(riddle.floor()), players(group, riddle.burden()), MOST_CARRIES * group) / 20.0;
            // Nobody gets anything done before they have been at a weight and at a pan.
            assertTrue(seconds > 3.5 && seconds < 16, seconds + " seconds: " + what);
        });
    }

    /** A small group only gets it for its larger riddles, and a large group nearly always has many weights. */
    @Test
    void manyWeightsGetOneOrTwoSecondsMore() {
        assertEquals(0, StrixScalesTime.counting(StrixScalesTime.FEW, 40));
        assertEquals(20, StrixScalesTime.counting(StrixScalesTime.FEW + 1, 40));
        assertEquals(40, StrixScalesTime.counting(StrixScalesTime.MANY, 40));
        assertEquals(40, StrixScalesTime.counting(20, 40));
        assertEquals(0, StrixScalesTime.counting(20, 0));
        for (int group = 1; group <= 4; group++) {
            int more = 0, most = 0, all = 0;
            for (int round = 0; round < 3; round++) {
                for (int i = 0; i < 400; i++, all++) {
                    Riddle riddle = create(round, group, random);
                    int ticks = StrixScalesTime.counting(riddle.weights().size() + fewest(riddle, group), 40);
                    if (ticks > 0) more++;
                    if (ticks == 40) most++;
                }
            }
            assertTrue(more > all / 10 && (group > 2 || more < all * 3 / 4), more + " of " + all + " for " + group);
        }
    }

    @Test
    void moreHandsAreQuicker() {
        List<Load> loads = lay(List.of(1, 1, 2, 2, 3, 3));
        // Only the weights count here, so that nobody can save a way by standing somewhere.
        int alone = StrixScalesTime.needed(9, loads, new int[]{1}, 6), two = StrixScalesTime.needed(9, loads, new int[]{1, 1}, 6), four = StrixScalesTime.needed(9, loads, new int[]{1, 1, 1, 1}, 6);
        assertTrue(alone > two && two > four, alone + ", " + two + ", " + four);
    }

    // -- Places

    @Test
    void weightsLieOnTheirPanAboveThePlaceInTheFloor() {
        for (int spot = 0; spot < 4; spot++) {
            assertTrue(StrixScalesBeam.spot(true, spot, 0, 0).getX() < -4, "the left pan is in the west");
            assertTrue(StrixScalesBeam.spot(false, spot, 0, 0).getX() > 4);
            // The left side is down while the angle is negative.
            Vector left = StrixScalesBeam.spot(true, spot, 0, -14), right = StrixScalesBeam.spot(false, spot, 0, -14);
            assertTrue(left.getY() < right.getY());
            // On top of a block. Whoever stands below has to fit.
            assertTrue(left.getY() + 1 - 0.55 > 1.9, "only " + left.getY());
            assertEquals(12.5 * StrixScalesBeam.SIZE / 16, StrixScalesBeam.spot(true, spot, 12.5, 0).getY() - StrixScalesBeam.spot(true, spot, 0, 0).getY(), 1e-9);
        }
        assertEquals(0, StrixScalesBeam.swung(0));
        assertEquals(1, StrixScalesBeam.swung(StrixScalesBeam.SWING_TICKS));
    }

    @Test
    void weightsOnTheFloorAreOutsideOfThePansAndApart() {
        assertTrue(StrixScalesFloor.PLACES.size() >= 8);
        List<Vector> places = StrixScalesFloor.PLACES.stream().map(angle -> StrixHalls.at(new Location(null, 0, 0, 0), angle, StrixScalesFloor.RADIUS).toVector()).toList();
        for (Vector place : places) {
            double pan = Math.min(place.distance(new Vector(StrixScales.PAN_AWAY, 0, 0)), place.distance(new Vector(-StrixScales.PAN_AWAY, 0, 0)));
            assertTrue(pan > StrixScales.PAN + StrixScalesFloor.CIRCLE + 0.5, "in a pan: " + pan);
            double next = places.stream().filter(other -> other != place).map(place::distance).min(Comparator.naturalOrder()).orElseThrow();
            assertTrue(next > 2 * StrixScalesFloor.CIRCLE + 2, "too close: " + next);
        }
    }

    @Test
    void theVerdictComesQuicklyAndTheLastWeightEarlyEnough() {
        assertTrue(StrixScales.VERDICT_TICKS >= 10 && StrixScales.VERDICT_TICKS <= 34);
        assertEquals(60, StrixScales.HOLD);
        // Somebody can still carry one more from the closest place.
        Location close = StrixHalls.at(new Location(null, 0, 0, 0), 90, StrixScalesFloor.RADIUS);
        assertTrue(StrixScales.LAST_WEIGHT > StrixScalesTime.oneMore(List.of(new Load(close.getX(), close.getZ(), 1))) + StrixScalesBeam.SWING_TICKS);
    }
}
