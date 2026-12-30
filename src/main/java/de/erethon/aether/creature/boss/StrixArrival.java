package de.erethon.aether.creature.boss;

import org.jetbrains.annotations.NotNull;

/** Nothing happens until somebody comes into the library. The others get a moment to follow before the door closes. */
final class StrixArrival extends StrixSection {

    private static final int WAITS = 100;
    /** If everybody is there already. */
    private static final int HURRIES = 20;

    private final StrixHalls halls;
    private int left = WAITS;

    StrixArrival(@NotNull StrixBoss her, @NotNull StrixHalls halls) {
        super(her);
        this.halls = halls;
    }

    @Override
    protected boolean tick() {
        long inside = players().stream().filter(player -> halls.isIn(StrixHalls.LIBRARY, player.getLocation())).count();
        if (inside == 0) {
            left = WAITS;
            return false;
        }
        if (inside == players().size()) left = Math.min(left, HURRIES);
        return --left <= 0;
    }
}
