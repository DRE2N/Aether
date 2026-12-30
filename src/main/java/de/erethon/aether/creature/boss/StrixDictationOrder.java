package de.erethon.aether.creature.boss;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/**
 * Watches in which order desks are stepped on. Somebody has to stand at a desk for a moment before it counts. A wrong desk
 * starts the order again. Whoever stands somewhere at that moment, or when it begins, has to leave before their desk can be
 * wrong, so that one mistake never causes the next one.
 */
final class StrixDictationOrder {

    /** Ticks that somebody has to stand at a desk. */
    static final int STAND = 20;

    /** What a desk has just turned out to be. */
    record Answer(int desk, boolean right) {
    }

    private final List<Integer> order;
    private final int[] stood;
    private final boolean[] excused;
    private int done;

    /** @param occupied at which desks somebody already stands */
    StrixDictationOrder(@NotNull List<Integer> order, boolean @NotNull [] occupied) {
        this.order = List.copyOf(order);
        stood = new int[occupied.length];
        excused = occupied.clone();
    }

    /** How many desks of the order have been right so far. */
    int done() {
        return done;
    }

    boolean isDone(int desk) {
        return order.subList(0, done).contains(desk);
    }

    boolean isComplete() {
        return done == order.size();
    }

    /** Ticks for which somebody has been standing there, 0 if it does not count right now. */
    int stood(int desk) {
        return stood[desk];
    }

    /**
     * To be called every tick.
     *
     * @return the desk that has just been decided, if there is one
     */
    @Nullable Answer tick(boolean @NotNull [] occupied) {
        if (isComplete()) return null;
        for (int desk = 0; desk < stood.length; desk++) {
            if (!occupied[desk]) excused[desk] = false;
            stood[desk] = occupied[desk] && !isDone(desk) && (!excused[desk] || desk == next()) ? stood[desk] + 1 : 0;
        }
        // The right one comes first if somebody else is wrong in the same tick.
        if (stood[next()] >= STAND) {
            int desk = next();
            stood[desk] = 0;
            done++;
            return new Answer(desk, true);
        }
        for (int desk = 0; desk < stood.length; desk++) {
            if (stood[desk] < STAND) continue;
            done = 0;
            Arrays.fill(stood, 0);
            System.arraycopy(occupied, 0, excused, 0, occupied.length);
            return new Answer(desk, false);
        }
        return null;
    }

    private int next() {
        return order.get(done);
    }
}
