package de.erethon.aether.creature.boss;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

/**
 * Decides which weights lie on the scales, so that the players who are there can always level them with everybody standing
 * in a pan. The difference is what lies on the left minus what lies on the right. Players count as positive on the right
 * and as negative on the left, so the beam is level when both are equal.
 */
final class StrixScalesPuzzle {

    static final int MOST_PIPS = 4;
    /** Places on a pan of the model. */
    static final int PLACES = 4;
    /** So many players have to change sides at most because of the last weight. */
    static final int MOST_MOVES = 2;
    private static final int NO_BURDEN = 1;

    /** A weight that she throws. */
    record Weight(boolean left, int pips) {

        int difference() {
            return left ? pips : -pips;
        }
    }

    /**
     * @param burden what the player with the burden weighs, 1 if there is none
     */
    record Riddle(@NotNull List<Weight> weights, int burden) {

        int difference() {
            return weights.stream().mapToInt(Weight::difference).sum();
        }
    }

    private StrixScalesPuzzle() {
    }

    /**
     * @param round  0 for the first
     * @param sides  where everybody stands right now: -1 left, 1 right, 0 in no pan. The first one gets the burden
     */
    static @NotNull Riddle create(int round, int @NotNull [] sides, @NotNull RandomGenerator random) {
        List<Riddle> riddles = new ArrayList<>();
        // Better one for which they have to split up.
        for (int slack = 1; slack >= 0 && riddles.isEmpty(); slack--) {
            for (int burden : round == 0 ? List.of(NO_BURDEN) : List.of(2, 3)) {
                int[] players = players(sides.length, burden);
                int most = sum(players) - slack;
                int now = standing(players, sides);
                for (int difference : reachable(players)) {
                    if (difference == 0 || Math.abs(difference) > most || difference == now) continue;
                    if (round >= 2 && last(players, difference, any -> true).isEmpty()) continue;
                    List<List<Weight>> piles = piles(difference, round == 0 ? 1 : 2);
                    if (!piles.isEmpty()) riddles.add(new Riddle(piles.get(random.nextInt(piles.size())), burden));
                }
            }
        }
        return riddles.get(random.nextInt(riddles.size()));
    }

    /**
     * One more weight, after which the players can still level the beam without all of them running.
     *
     * @param now  what the players weigh together right now, so that the beam is not level at once
     * @param room which side still has a place, asked with true for the left one
     * @return null if there is none
     */
    static @Nullable Weight last(int @NotNull [] players, int difference, int now, @NotNull Predicate<Boolean> room, @NotNull RandomGenerator random) {
        List<Weight> weights = last(players, difference, after -> after != now).stream().filter(weight -> room.test(weight.left())).toList();
        return weights.isEmpty() ? null : weights.get(random.nextInt(weights.size()));
    }

    private static List<Weight> last(int[] players, int difference, IntPredicate allowed) {
        List<Weight> weights = new ArrayList<>();
        for (Weight weight : all()) {
            int after = difference + weight.difference();
            if (after != 0 && allowed.test(after) && isReachable(players, after) && moves(players, difference, after) <= MOST_MOVES) weights.add(weight);
        }
        return weights;
    }

    /**
     * Somebody has fallen or come back, and the players who are there now may not be able to level it any more.
     *
     * @return the weight that helps best, or null if none is needed or helps
     */
    static @Nullable Weight mend(int @NotNull [] players, int difference, @NotNull Predicate<Boolean> room) {
        int off = off(players, difference);
        if (off == 0) return null;
        return all().stream().filter(weight -> room.test(weight.left()) && off(players, difference + weight.difference()) < off)
                .min(Comparator.<Weight>comparingInt(weight -> off(players, difference + weight.difference())).thenComparingInt(Weight::pips)).orElse(null);
    }

    /** How far the difference is from one that the players can level. */
    private static int off(int[] players, int difference) {
        return reachable(players).stream().filter(sum -> sum != 0).mapToInt(sum -> Math.abs(sum - difference)).min().orElse(0);
    }

    static boolean isReachable(int @NotNull [] players, int difference) {
        return reachable(players).contains(difference);
    }

    /** What the players can weigh together if everybody stands in a pan. */
    static @NotNull TreeSet<Integer> reachable(int @NotNull [] players) {
        TreeSet<Integer> sums = new TreeSet<>();
        for (int right = 0; right < 1 << players.length; right++) sums.add(sum(players, right));
        return sums;
    }

    /** How many players have to change sides at most to get from any solution of one difference to the closest one of another. */
    static int moves(int @NotNull [] players, int from, int to) {
        int most = 0;
        for (int before = 0; before < 1 << players.length; before++) {
            if (sum(players, before) != from) continue;
            int fewest = Integer.MAX_VALUE;
            for (int after = 0; after < 1 << players.length; after++) {
                if (sum(players, after) == to) fewest = Math.min(fewest, Integer.bitCount(before ^ after));
            }
            most = Math.max(most, fewest);
        }
        return most;
    }

    /** What the players weigh together where they stand. */
    static int standing(int @NotNull [] players, int @NotNull [] sides) {
        int sum = 0;
        for (int i = 0; i < players.length; i++) sum += players[i] * sides[i];
        return sum;
    }

    /** The first one carries the burden. */
    static int @NotNull [] players(int count, int burden) {
        int[] players = new int[count];
        for (int i = 0; i < count; i++) players[i] = i == 0 ? burden : NO_BURDEN;
        return players;
    }

    private static int sum(int[] players) {
        return sum(players, -1);
    }

    /** @param right a bit for everybody who stands on the right */
    private static int sum(int[] players, int right) {
        int sum = 0;
        for (int i = 0; i < players.length; i++) sum += (right >> i & 1) == 1 ? players[i] : -players[i];
        return sum;
    }

    private static List<Weight> all() {
        List<Weight> all = new ArrayList<>();
        for (int pips = 1; pips <= MOST_PIPS; pips++) {
            all.add(new Weight(true, pips));
            all.add(new Weight(false, pips));
        }
        return all;
    }

    /** All ways to get this difference with at least one weight on each side. */
    private static List<List<Weight>> piles(int difference, int mostOnASide) {
        List<List<Weight>> piles = new ArrayList<>();
        for (List<Weight> left : piles(true, mostOnASide)) {
            for (List<Weight> right : piles(false, mostOnASide)) {
                List<Weight> pile = new ArrayList<>(left);
                pile.addAll(right);
                if (pile.stream().mapToInt(Weight::difference).sum() == difference) piles.add(pile);
            }
        }
        return piles;
    }

    private static List<List<Weight>> piles(boolean left, int most) {
        List<List<Weight>> piles = new ArrayList<>();
        for (int first = 1; first <= MOST_PIPS; first++) {
            piles.add(List.of(new Weight(left, first)));
            for (int second = 1; most > 1 && second <= first; second++) piles.add(List.of(new Weight(left, first), new Weight(left, second)));
        }
        return piles;
    }
}
