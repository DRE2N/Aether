package de.erethon.aether.creature.boss;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Watches in which order players step on desks. Somebody has to stand at a desk for a moment before it counts. A wrong desk
 * starts the order again. Whoever stands somewhere at that moment, or when it begins, has to leave before their desk can be
 * wrong, so that one mistake never causes the next one.
 *
 * <p>If they take turns, whoever has set a sign has to wait until somebody else has set the next one. Until then it does not
 * matter where they stand.
 */
final class StrixDictationOrder {

    /** Ticks that somebody has to stand at a desk. */
    static final int STAND = 20;

    /** What a desk has just turned out to be. */
    record Answer(int desk, boolean right) {
    }

    private static final class Stand {
        private final int desk;
        private int ticks;
        /** This desk cannot be wrong until they have left it. */
        private boolean excused;

        private Stand(int desk) {
            this.desk = desk;
        }
    }

    private final List<Integer> order;
    private final Map<UUID, Stand> stands = new LinkedHashMap<>();
    private boolean turns;
    private @Nullable UUID last;
    private int done;

    /** @param standing who already stands at which desk */
    StrixDictationOrder(@NotNull List<Integer> order, @NotNull Map<UUID, Integer> standing) {
        this.order = List.copyOf(order);
        standing.forEach((player, desk) -> stands.put(player, new Stand(desk)));
        excuse();
    }

    /** How many desks of the order have been right so far. */
    int done() {
        return done;
    }

    @NotNull List<Integer> left() {
        return order.subList(done, order.size());
    }

    boolean isDone(int desk) {
        return order.subList(0, done).contains(desk);
    }

    boolean isComplete() {
        return done == order.size();
    }

    /** Whether somebody has to let the others go first. */
    boolean waits(@NotNull UUID player) {
        return turns && player.equals(last);
    }

    /** Ticks for which somebody has been standing there, 0 if it does not count right now. */
    int stood(int desk) {
        return stands.values().stream().filter(stand -> stand.desk == desk).mapToInt(stand -> stand.ticks).max().orElse(0);
    }

    /**
     * To be called every tick.
     *
     * @param standing who stands at which desk
     * @param turns    whether nobody may set two signs in a row right now
     * @return the desk that has just been decided, if there is one
     */
    @Nullable Answer tick(@NotNull Map<UUID, Integer> standing, boolean turns) {
        this.turns = turns;
        if (isComplete()) return null;
        stands.entrySet().removeIf(entry -> !Integer.valueOf(entry.getValue().desk).equals(standing.get(entry.getKey())));
        standing.forEach((player, desk) -> stands.computeIfAbsent(player, any -> new Stand(desk)));
        int next = order.get(done);
        stands.forEach((player, stand) -> {
            if (waits(player)) stand.excused = true;
            boolean counts = !waits(player) && !isDone(stand.desk) && (!stand.excused || stand.desk == next);
            stand.ticks = counts ? stand.ticks + 1 : 0;
        });
        // The right one comes first if somebody else is wrong in the same tick.
        UUID right = longest(stand -> stand.desk == next);
        if (right != null) {
            done++;
            last = right;
            stands.values().stream().filter(stand -> stand.desk == next).forEach(stand -> stand.ticks = 0);
            return new Answer(next, true);
        }
        UUID wrong = longest(stand -> true);
        if (wrong == null) return null;
        done = 0;
        last = null;
        excuse();
        return new Answer(stands.get(wrong).desk, false);
    }

    /** Who has stood long enough at one of these desks, and longer than all others. */
    private @Nullable UUID longest(Predicate<Stand> where) {
        return stands.entrySet().stream().filter(entry -> entry.getValue().ticks >= STAND && where.test(entry.getValue()))
                .max(Comparator.comparingInt(entry -> entry.getValue().ticks)).map(Map.Entry::getKey).orElse(null);
    }

    private void excuse() {
        for (Stand stand : stands.values()) {
            stand.ticks = 0;
            stand.excused = true;
        }
    }
}
