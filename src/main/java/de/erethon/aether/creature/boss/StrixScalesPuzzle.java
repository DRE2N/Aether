package de.erethon.aether.creature.boss;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Decides which weights lie on the scales and which on the floor, so that the players who are there can always level the
 * beam. The difference is what lies on the left minus what lies on the right. Everybody can carry a weight from the floor to
 * either pan, and stand in a pan or outside, where they do not count.
 */
final class StrixScalesPuzzle {

    static final int MOST_PIPS = 4;
    /** She puts at most that many weights on a pan before they may touch anything. */
    static final int MOST_ON_PAN = 5;
    /** Nobody has to carry more than that many weights in a round, and a whole group not more than that for each of them. */
    static final int MOST_CARRIES = 2;
    static final int LAST_ROUND = 2;
    private static final int NO_BURDEN = 1;
    /** What {@link #fewest} says if nothing helps. */
    static final int NEVER = 99;

    /** Weights on the floor for one player and for each group that is larger. */
    private static final int[] ON_FLOOR = {5, 6, 7, 8};
    /** The fewest and the most weights that have to be carried, by round and by the size of the group. In the last round one more falls later. */
    private static final int[][][] CARRIES = {
            {{2, 2}, {2, 3}, {3, 3}, {3, 4}},
            {{2, 2}, {3, 3}, {3, 4}, {4, 5}},
            {{1, 2}, {2, 3}, {3, 4}, {4, 5}}
    };
    private static final int ONES = 2;
    /** So often it looks for a riddle in which it is a mistake to begin with the largest weights. */
    private static final int TRIES = 30;

    /** A weight that lies on a pan. */
    record Weight(boolean left, int pips) {

        int difference() {
            return left ? pips : -pips;
        }
    }

    /**
     * @param weights what she throws onto the pans
     * @param floor   what lies around the hall
     * @param burden  what the player with the burden weighs, 1 if there is none
     * @param veiled  which of the weights on the pans nobody can read, or -1
     */
    record Riddle(@NotNull List<Weight> weights, @NotNull List<Integer> floor, int burden, int veiled) {

        int difference() {
            return weights.stream().mapToInt(Weight::difference).sum();
        }
    }

    private StrixScalesPuzzle() {
    }

    /**
     * @param round 0 for the first
     * @param group how many players there are, at least 1
     */
    static @NotNull Riddle create(int round, int group, @NotNull RandomGenerator random) {
        int size = Math.min(group, ON_FLOOR.length);
        int[] carries = CARRIES[Math.min(round, LAST_ROUND)][size - 1];
        Riddle riddle = null;
        for (int attempt = 0; riddle == null || attempt < TRIES && !isTrap(riddle, group); attempt++) {
            Riddle next = attempt(round, group, ON_FLOOR[size - 1], carries[0], carries[1], random);
            if (next != null) riddle = next;
        }
        return riddle;
    }

    private static @Nullable Riddle attempt(int round, int group, int onFloor, int fewest, int most, RandomGenerator random) {
        int burden = round == 1 ? random.nextInt(2, 4) : NO_BURDEN;
        int[] players = players(group, burden);
        List<Integer> floor = new ArrayList<>(Collections.nCopies(ONES, 1));
        while (floor.size() < onFloor) floor.add(random.nextInt(1, MOST_PIPS + 1));
        Collections.shuffle(floor, random(random));
        int[] needed = needed(floor, players);
        List<Integer> differences = new ArrayList<>();
        for (int difference = 1; difference < Math.min(needed.length, MOST_ON_PAN * MOST_PIPS); difference++) {
            int count = needed[difference];
            if (count >= fewest && count <= most) differences.add(difference);
        }
        if (differences.isEmpty()) return null;
        List<Weight> weights = piles(differences.get(random.nextInt(differences.size())), random.nextBoolean(), random);
        return new Riddle(weights, List.copyOf(floor), burden, round == LAST_ROUND ? random.nextInt(weights.size()) : -1);
    }

    /** Weights with this difference and at least one on each side. */
    private static List<Weight> piles(int difference, boolean left, RandomGenerator random) {
        int light = random.nextInt(1, Math.min(2 * MOST_PIPS, MOST_ON_PAN * MOST_PIPS - difference) + 1);
        List<Weight> weights = new ArrayList<>();
        for (int pips : split(difference + light, random)) weights.add(new Weight(left, pips));
        for (int pips : split(light, random)) weights.add(new Weight(!left, pips));
        Collections.shuffle(weights, random(random));
        return List.copyOf(weights);
    }

    /** As few weights as possible or one more, so that they can still be counted. */
    private static List<Integer> split(int sum, RandomGenerator random) {
        int fewest = (sum + MOST_PIPS - 1) / MOST_PIPS, count = Math.min(Math.min(sum, MOST_ON_PAN), fewest + random.nextInt(2));
        Integer[] parts = new Integer[count];
        Arrays.fill(parts, 1);
        for (int left = sum - count; left > 0; ) {
            int part = random.nextInt(count);
            if (parts[part] == MOST_PIPS) continue;
            parts[part]++;
            left--;
        }
        return List.of(parts);
    }

    private static java.util.Random random(RandomGenerator random) {
        return java.util.Random.from(random);
    }

    // -- What it takes

    static int fewest(@NotNull Riddle riddle, int group) {
        return fewest(riddle.difference(), riddle.floor, players(group, riddle.burden));
    }

    /**
     * How many weights have to be carried at least until the beam can be level with everybody where they are needed.
     *
     * @param floor what can still be carried
     * @return {@link #NEVER} if it cannot be done any more
     */
    static int fewest(int difference, @NotNull Collection<Integer> floor, int @NotNull [] players) {
        int[] needed = needed(floor, players);
        return Math.abs(difference) < needed.length ? needed[Math.abs(difference)] : NEVER;
    }

    /** The same for every difference from 0 on. It does not matter which side is heavier. */
    private static int[] needed(Collection<Integer> floor, int[] players) {
        int most = floor.stream().mapToInt(Integer::intValue).sum() + Arrays.stream(players).sum();
        // Fewest weights that add up to a sum, shifted so that it can be negative.
        int[] sums = new int[2 * most + 1];
        Arrays.fill(sums, NEVER);
        sums[most] = 0;
        for (int pips : floor) {
            int[] next = sums.clone();
            for (int i = 0; i < sums.length; i++) {
                if (sums[i] == NEVER) continue;
                next[i + pips] = Math.min(next[i + pips], sums[i] + 1);
                next[i - pips] = Math.min(next[i - pips], sums[i] + 1);
            }
            sums = next;
        }
        for (int player : players) {
            int[] next = sums.clone();
            for (int i = 0; i < sums.length; i++) {
                if (sums[i] == NEVER) continue;
                next[i + player] = Math.min(next[i + player], sums[i]);
                next[i - player] = Math.min(next[i - player], sums[i]);
            }
            sums = next;
        }
        return Arrays.copyOfRange(sums, most, sums.length);
    }

    /** Whether the players can level this difference without another weight. */
    static boolean isReachable(int @NotNull [] players, int difference) {
        return fewest(difference, List.of(), players) == 0;
    }

    /**
     * Whether it is a mistake to always carry the largest weight onto the lighter side. Somebody alone then has to walk more
     * often than they can. A group can make up for it by where they stand, but the weights do not get level that way as
     * quickly as they could.
     */
    static boolean isTrap(@NotNull Riddle riddle, int group) {
        if (group == 1) return largestFirst(riddle, players(1, riddle.burden)) > MOST_CARRIES;
        int[] nobody = {};
        return largestFirst(riddle, nobody) > fewest(riddle.difference(), riddle.floor, nobody);
    }

    /** How many weights it takes if the largest that is left always goes onto the lighter side. */
    static int largestFirst(@NotNull Riddle riddle, int @NotNull [] players) {
        List<Integer> floor = riddle.floor.stream().sorted(Comparator.reverseOrder()).toList();
        int difference = riddle.difference();
        for (int carried = 0; ; carried++) {
            if (isReachable(players, difference)) return carried;
            if (carried == floor.size()) return NEVER;
            difference -= Integer.signum(difference) * floor.get(carried);
        }
    }

    // -- What she throws later

    /**
     * One more weight that takes the beam out of balance, after which they can still level it. If they were done and may
     * carry another weight they have to, otherwise it is enough to stand somewhere else. If they were not done yet, they are
     * as far away from it as before.
     *
     * @param now     what the players weigh right now, positive on the right
     * @param floor   what can still be carried
     * @param carries weights that they can still be asked to carry
     */
    static @NotNull Weight last(int @NotNull [] players, int difference, int now, @NotNull Collection<Integer> floor, int carries, @NotNull RandomGenerator random) {
        int before = fewest(difference, floor, players), wanted = before > 0 ? before : Math.min(1, carries);
        List<Weight> weights = all().stream().filter(weight -> difference + weight.difference() != now).toList();
        int closest = weights.stream().mapToInt(weight -> Math.abs(after(weight, players, difference, floor) - wanted)).min().orElseThrow();
        List<Weight> best = weights.stream().filter(weight -> Math.abs(after(weight, players, difference, floor) - wanted) == closest).toList();
        // Rather too easy than impossible.
        int easiest = best.stream().mapToInt(weight -> after(weight, players, difference, floor)).min().orElseThrow();
        List<Weight> fair = best.stream().filter(weight -> after(weight, players, difference, floor) == easiest).toList();
        return fair.get(random.nextInt(fair.size()));
    }

    /**
     * Somebody has fallen, and those who are left may not be able to level it any more.
     *
     * @param carries weights that they can be asked to carry
     * @return the weight that helps best, or null if none is needed
     */
    static @Nullable Weight mend(int @NotNull [] players, int difference, @NotNull Collection<Integer> floor, int carries) {
        if (fewest(difference, floor, players) <= carries) return null;
        return all().stream().min(Comparator.<Weight>comparingInt(weight -> after(weight, players, difference, floor))
                .thenComparingInt(weight -> Math.abs(difference + weight.difference())).thenComparingInt(Weight::pips)).orElseThrow();
    }

    private static int after(Weight weight, int[] players, int difference, Collection<Integer> floor) {
        return fewest(difference + weight.difference(), floor, players);
    }

    private static List<Weight> all() {
        List<Weight> all = new ArrayList<>();
        for (int pips = 1; pips <= MOST_PIPS; pips++) {
            all.add(new Weight(true, pips));
            all.add(new Weight(false, pips));
        }
        return all;
    }

    /**
     * What the players weigh together where they stand, positive on the right.
     *
     * @param sides -1 for the left pan, 1 for the right one, 0 for none
     */
    static int standing(int @NotNull [] players, int @NotNull [] sides) {
        int sum = 0;
        for (int i = 0; i < players.length; i++) sum += players[i] * sides[i];
        return sum;
    }

    /** What everybody weighs. The first one carries the burden. */
    static int @NotNull [] players(int count, int burden) {
        int[] players = new int[count];
        Arrays.fill(players, NO_BURDEN);
        players[0] = burden;
        return players;
    }
}
