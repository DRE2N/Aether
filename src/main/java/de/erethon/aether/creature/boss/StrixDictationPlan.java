package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** The numbers of the {@link StrixDictation}: how much she reads, which books change places and how long it takes. */
final class StrixDictationPlan {

    private static final int SIGNS = 4;
    /** Ticks from one sign to the next in the first round, and how much faster every further round is. */
    private static final int PER_SIGN = 20;
    private static final int FASTER = 2;
    static final int SWAPS = 3;

    /** What somebody who sprints covers in a tick. */
    static final double SPEED = 0.27;
    /** Ticks from beside a circle into it. */
    private static final int STEP_IN = 4;

    /** Two books that change places. */
    record Swap(int first, int second) {

        boolean isSame(Swap other) {
            return first == other.first && second == other.second || first == other.second && second == other.first;
        }
    }

    private StrixDictationPlan() {
    }

    /** How many signs she reads. Somebody alone has to remember one less. */
    static int length(int round, int group) {
        return SIGNS + round - (group < 2 ? 1 : 0);
    }

    static int perSign(int round) {
        return PER_SIGN - FASTER * round;
    }

    /** Whether nobody may set two signs in a row. */
    static boolean takesTurns(int group) {
        return group > 1;
    }

    static @NotNull List<Swap> swaps(int books, @NotNull RandomGenerator random) {
        List<Swap> swaps = new ArrayList<>();
        while (swaps.size() < SWAPS) {
            int first = random.nextInt(books), second = random.nextInt(books);
            Swap swap = new Swap(first, second);
            // Two books that fly straight back would only cost time.
            if (first != second && (swaps.isEmpty() || !swaps.getLast().isSame(swap))) swaps.add(swap);
        }
        return swaps;
    }

    /**
     * Ticks that a group needs which makes no mistake and never hesitates. They begin in the middle and take turns, and
     * whoever comes next is already on the way to their desk.
     *
     * @param order places of the desks, see {@link StrixHalls#PLACES}
     */
    static int needed(@NotNull List<Integer> order, int group) {
        double[] free = new double[group];
        int[] at = new int[group];
        double now = 0;
        for (int step = 0; step < order.size(); step++) {
            int who = step % group, desk = order.get(step);
            double there = free[who] + (step < group ? toRing() : between(at[who], desk)) / SPEED;
            now = Math.max(now + (step == 0 ? 0 : STEP_IN), there) + StrixDictationOrder.STAND;
            free[who] = now;
            at[who] = desk;
        }
        return (int) Math.ceil(now);
    }

    private static double toRing() {
        return StrixDictation.CIRCLE_RADIUS - StrixDictation.INSIDE;
    }

    /** From one circle to the edge of another. */
    private static double between(int from, int to) {
        double angle = Math.toRadians(StrixHalls.PLACES.get(from) - StrixHalls.PLACES.get(to));
        return Math.max(0, 2 * StrixDictation.CIRCLE_RADIUS * Math.abs(Math.sin(angle / 2)) - StrixDictation.INSIDE);
    }

    /**
     * Where a book is on its way. Two that change places fly past each other, because each keeps to its own right.
     *
     * @param share of the time, from 0 to 1
     */
    static @NotNull Location flight(@NotNull Location from, @NotNull Location to, double share, double high, double aside) {
        double way = share * share * (3 - 2 * share), arc = Math.sin(Math.PI * share);
        Vector ahead = to.toVector().subtract(from.toVector());
        Vector right = new Vector(-ahead.getZ(), 0, ahead.getX());
        if (right.lengthSquared() > 0) right.normalize().multiply(aside * arc);
        Location place = from.clone().add(ahead.multiply(way)).add(right).add(0, high * arc, 0);
        double turn = Math.IEEEremainder(to.getYaw() - from.getYaw(), 360);
        place.setYaw((float) (from.getYaw() + turn * way));
        return place;
    }
}
