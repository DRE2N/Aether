package de.erethon.aether.creature.boss;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * How long a round of the {@link StrixScales} takes a group that knows the answer, runs at once and shares the work well.
 * Everything is measured from the middle of the hall, x to the east and z to the south.
 */
final class StrixScalesTime {

    private static final double SPEED = StrixDictationPlan.SPEED;
    /** Whoever comes from outside stops this far behind the edge. */
    private static final double INSIDE = 0.5;
    private static final double LEAVES = 1.5;
    /** In the last round: the beam settles, she throws, and they see where it falls. */
    static final int LAST_WEIGHT = 24;

    /** Nobody needs longer to add up that many weights, and from the other number on it takes longest. */
    static final int FEW = 8;
    static final int MANY = 11;

    /** A weight that can be carried. */
    record Load(double x, double z, int pips) {
    }

    private StrixScalesTime() {
    }

    /**
     * Ticks until the beam is level.
     *
     * @param difference what the left pan weighs more than the right one
     * @param carries    weights that they carry at most
     * @return a guess for the most they can carry if there is no solution
     */
    static int needed(int difference, @NotNull List<Load> loads, int @NotNull [] players, int carries) {
        int fewest = StrixScalesPuzzle.fewest(difference, loads.stream().map(Load::pips).toList(), players);
        // One more than necessary can be quicker, for example if the largest weights are far away.
        int most = Math.min(Math.max(fewest, carries), fewest + 1);
        double[] best = {Double.MAX_VALUE};
        search(difference, loads, players, most, 0, new ArrayList<>(), best);
        return (int) Math.ceil(best[0] == Double.MAX_VALUE ? StrixScalesPuzzle.MOST_CARRIES * (first(loads.getFirst(), true) + again(loads.getFirst(), true, true)) : best[0]);
    }

    /** Ticks for one more weight, from a pan and back to it. Only few weights fit then, so it counts with the one that is farthest away. */
    static int oneMore(@NotNull List<Load> loads) {
        return (int) Math.round(loads.stream().mapToDouble(load -> Math.min(again(load, true, true), again(load, false, false))).max().orElse(0));
    }

    /**
     * Ticks to add up the weights, on top of the time for the way.
     *
     * @param weights those on the pans and those that have to be carried there
     * @param most    for {@link #MANY} of them. It begins with half of that as soon as there are more than {@link #FEW}
     */
    static int counting(int weights, int most) {
        if (weights <= FEW) return 0;
        return (int) Math.round(most * (0.5 + 0.5 * Math.min(1, (double) (weights - FEW - 1) / (MANY - FEW - 1))));
    }

    private record Carry(Load load, boolean left) {
    }

    private static void search(int difference, List<Load> loads, int[] players, int most, int from, List<Carry> chosen, double[] best) {
        if (StrixScalesPuzzle.isReachable(players, difference)) best[0] = Math.min(best[0], share(difference, chosen, players));
        if (chosen.size() == most) return;
        for (int i = from; i < loads.size(); i++) {
            for (boolean left : new boolean[]{true, false}) {
                Carry carry = new Carry(loads.get(i), left);
                chosen.add(carry);
                search(difference + (left ? carry.load.pips : -carry.load.pips), loads, players, most, i + 1, chosen, best);
                chosen.removeLast();
            }
        }
    }

    /** Whoever is free first takes the longest way that is left. In the end everybody goes where they have to stand. */
    private static double share(int difference, List<Carry> carries, int[] players) {
        List<Carry> longest = new ArrayList<>(carries);
        longest.sort(Comparator.comparingDouble((Carry carry) -> first(carry.load, carry.left)).reversed());
        double[] free = new double[players.length];
        // -1 in the left pan, 1 in the right one, 0 in the middle.
        int[] at = new int[players.length];
        for (Carry carry : longest) {
            int who = 0;
            for (int i = 1; i < free.length; i++) if (free[i] < free[who]) who = i;
            free[who] += at[who] == 0 ? first(carry.load, carry.left) : again(carry.load, at[who] < 0, carry.left);
            at[who] = carry.left ? -1 : 1;
        }
        double done = Arrays.stream(free).max().orElse(0), best = Double.MAX_VALUE;
        int ways = (int) Math.pow(3, players.length);
        for (int way = 0; way < ways; way++) {
            int sum = 0;
            double last = done;
            for (int i = 0, rest = way; i < players.length; i++, rest /= 3) {
                int side = rest % 3 - 1;
                sum += side * players[i];
                last = Math.max(last, free[i] + move(at[i], side));
            }
            if (sum == difference) best = Math.min(best, last);
        }
        return best;
    }

    private static double move(int from, int to) {
        if (from == to) return 0;
        double gap = StrixScales.PAN_AWAY - StrixScales.PAN + INSIDE;
        return (from == 0 ? gap : to == 0 ? LEAVES : LEAVES + 2 * gap) / SPEED;
    }

    /** From the middle to the weight and with it to a pan. */
    private static double first(Load load, boolean left) {
        return Math.hypot(load.x, load.z) / SPEED - inside(StrixScalesFloor.CIRCLE) + carry(load, left);
    }

    /** The same from where they have put down the last one. */
    private static double again(Load load, boolean fromLeft, boolean left) {
        double pan = fromLeft ? -StrixScales.PAN_AWAY : StrixScales.PAN_AWAY;
        double way = Math.hypot(load.x - pan, load.z) - (StrixScales.PAN - LEAVES);
        return way / SPEED - inside(StrixScalesFloor.CIRCLE) + carry(load, left);
    }

    private static double carry(Load load, boolean left) {
        double pan = left ? -StrixScales.PAN_AWAY : StrixScales.PAN_AWAY;
        double way = Math.hypot(load.x - pan, load.z) - StrixScalesFloor.CIRCLE;
        return way / SPEED - inside(StrixScales.PAN) + 2 * StrixScalesFloor.STAND;
    }

    private static double inside(double radius) {
        return (radius - INSIDE) / SPEED;
    }
}
