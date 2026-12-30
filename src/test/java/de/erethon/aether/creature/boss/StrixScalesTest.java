package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.boss.StrixScalesPuzzle.Riddle;
import de.erethon.aether.creature.boss.StrixScalesPuzzle.Weight;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static de.erethon.aether.creature.boss.StrixScalesPuzzle.*;
import static org.junit.jupiter.api.Assertions.*;

class StrixScalesTest {

    private static final int TIMES = 3000;
    private final Random random = new Random(5);

    private int[] sides(int count) {
        return random.ints(count, -1, 2).toArray();
    }

    private static long on(List<Weight> weights, boolean left) {
        return weights.stream().filter(weight -> weight.left() == left).count();
    }

    @Test
    void everyRoundCanBeSolvedByWhoeverIsThere() {
        for (int count = 1; count <= 4; count++) {
            for (int round = 0; round < 3; round++) {
                for (int i = 0; i < TIMES; i++) {
                    int[] sides = sides(count);
                    Riddle riddle = create(round, sides, random);
                    int[] players = players(count, riddle.burden());
                    String what = riddle + " for " + count + " in round " + round;
                    assertTrue(isReachable(players, riddle.difference()), what);
                    // Neither staying where they are nor going away is a solution.
                    assertNotEquals(standing(players, sides), riddle.difference(), what);
                    assertNotEquals(0, riddle.difference(), what);
                    assertEquals(round == 0, riddle.burden() == 1, what);
                    assertTrue(on(riddle.weights(), true) >= 1 && on(riddle.weights(), false) >= 1, what);
                    assertTrue(on(riddle.weights(), true) <= 2 && on(riddle.weights(), false) <= 2, what);
                    assertTrue(riddle.weights().stream().allMatch(weight -> weight.pips() >= 1 && weight.pips() <= MOST_PIPS), what);
                }
            }
        }
    }

    @Test
    void theFirstRoundTeachesTheRule() {
        for (int count = 1; count <= 4; count++) {
            for (int i = 0; i < TIMES; i++) {
                Riddle riddle = create(0, sides(count), random);
                assertEquals(2, riddle.weights().size());
                assertTrue(Math.abs(riddle.difference()) <= 2, riddle.toString());
            }
        }
    }

    @Test
    void biggerGroupsHaveToSplitUp() {
        for (int count = 3; count <= 4; count++) {
            for (int round = 0; round < 3; round++) {
                for (int i = 0; i < TIMES; i++) {
                    Riddle riddle = create(round, sides(count), random);
                    assertTrue(Math.abs(riddle.difference()) < count - 1 + riddle.burden(), riddle.toString());
                }
            }
        }
    }

    @Test
    void theLastWeightNeedsAnotherSolutionThatIsNotFar() {
        for (int count = 1; count <= 4; count++) {
            for (int i = 0; i < TIMES; i++) {
                Riddle riddle = create(2, sides(count), random);
                int[] players = players(count, riddle.burden());
                Weight last = StrixScalesPuzzle.last(players, riddle.difference(), riddle.difference(), left -> true, random);
                assertNotNull(last, riddle + " for " + count);
                int after = riddle.difference() + last.difference();
                assertNotEquals(riddle.difference(), after);
                assertNotEquals(0, after);
                assertTrue(isReachable(players, after));
                assertTrue(moves(players, riddle.difference(), after) <= MOST_MOVES);
            }
        }
    }

    @Test
    void whoeverIsLeftCanStillSolveIt() {
        for (int i = 0; i < TIMES; i++) {
            int round = random.nextInt(3), before = 1 + random.nextInt(4), after = 1 + random.nextInt(4);
            Riddle riddle = create(round, sides(before), random);
            // The one with the burden may be the one who has fallen.
            int[] players = players(after, random.nextBoolean() ? riddle.burden() : 1);
            int difference = riddle.difference();
            int[] places = {(int) on(riddle.weights(), true), (int) on(riddle.weights(), false)};
            for (int more = 0; more < 3; more++) {
                Weight weight = mend(players, difference, left -> places[left ? 0 : 1] < PLACES);
                if (weight == null) break;
                difference += weight.difference();
                places[weight.left() ? 0 : 1]++;
            }
            assertTrue(isReachable(players, difference) && difference != 0, riddle + " for " + after + " instead of " + before);
        }
    }

    @Test
    void riddlesDiffer() {
        Set<Riddle> riddles = new HashSet<>();
        for (int i = 0; i < 200; i++) riddles.add(create(1, new int[4], random));
        assertTrue(riddles.size() > 50, "only " + riddles.size());
    }

    @Test
    void weightsLieOnTheirPanAboveThePlaceInTheFloor() {
        for (int spot = 0; spot < PLACES; spot++) {
            assertTrue(StrixScalesBeam.spot(true, spot, 0).getX() < -4, "the left pan is in the west");
            assertTrue(StrixScalesBeam.spot(false, spot, 0).getX() > 4);
            // The left side is down while the angle is negative.
            Vector left = StrixScalesBeam.spot(true, spot, -14), right = StrixScalesBeam.spot(false, spot, -14);
            assertTrue(left.getY() < right.getY());
            // On top of a block. Whoever stands below has to fit.
            assertTrue(left.getY() + 1 - 0.55 > 1.9, "only " + left.getY());
        }
        assertEquals(0, StrixScalesBeam.swung(0));
        assertEquals(1, StrixScalesBeam.swung(StrixScalesBeam.SWING_TICKS));
    }

    @Test
    void theVerdictComesQuicklyAndTheLastWeightEarlyEnough() {
        assertTrue(StrixScales.VERDICT_TICKS >= 10 && StrixScales.VERDICT_TICKS <= 34);
        // The scales need two swings, and somebody has to run from one pan to the other.
        assertTrue(StrixScales.LAST_WEIGHT > 2 * StrixScalesBeam.SWING_TICKS + (18 - 2 * StrixScales.PAN) / 5.6 * 20 + 20);
    }
}
