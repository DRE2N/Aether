package de.erethon.aether.creature.boss;

import org.jetbrains.annotations.NotNull;

import java.util.Collection;

/**
 * The ticks from the first to the last moment in which something can hit. Two guardians that fight side by side keep
 * theirs apart, so that nobody has to dodge both at once.
 */
record StrixPorcelainPace(long from, long until) {

    /** Fewest ticks between a hit of one of them and a hit of the other. */
    static final int APART = 12;
    /** A move that has been chosen shows its first frame in the next tick. */
    private static final int BEGINS_IN = 1;

    /** @return when a move can hit, counted from its first frame, or null if it hits nobody */
    static StrixPorcelainPace of(@NotNull BossMove move) {
        if (move.strikes().isEmpty()) return null;
        int first = move.strikes().getFirst().tick();
        // Whoever stands in its way is hit as soon as it runs.
        if (move.isTrampling()) first = Math.min(first, move.dash().from());
        return new StrixPorcelainPace(first, move.strikes().getLast().tick());
    }

    /** @return when anything can hit that is begun in this tick, whichever of the moves it is */
    static StrixPorcelainPace of(@NotNull Collection<BossMove> moves, long now) {
        long from = Long.MAX_VALUE, until = 0;
        for (BossMove move : moves) {
            StrixPorcelainPace pace = of(move);
            if (pace == null) continue;
            from = Math.min(from, pace.from);
            until = Math.max(until, pace.until);
        }
        return new StrixPorcelainPace(from, until).at(now + BEGINS_IN);
    }

    StrixPorcelainPace at(long start) {
        return new StrixPorcelainPace(start + from, start + until);
    }

    boolean clashes(@NotNull StrixPorcelainPace other) {
        return from - other.until < APART && other.from - until < APART;
    }
}
