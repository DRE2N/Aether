package de.erethon.aether.creature.boss;

import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.NotNull;

/** She blinks: two lids close over the picture of everybody, and when they open again they are somewhere else. */
final class StrixBlink extends StrixSection {

    static final Key LIDS = Key.key("aether", "strix_lids");
    /** The effect only knows the time of the world, so it can only begin at every multiple of this. A day has to be one as well. */
    static final int PERIOD = 60;
    /** Everything is black, and nobody sees that they are moved. */
    static final int DARK_AT = 20;
    static final int TICKS = 44;
    private static final Key WHOOSH = Key.key("entity.phantom.flap");

    private final Runnable swap;
    /** Ticks since the lids have begun to close, or -1 before that. */
    private int closing = -1;

    /** @param swap happens while it is dark */
    StrixBlink(@NotNull StrixBoss her, @NotNull Runnable swap) {
        super(her);
        this.swap = swap;
    }

    static boolean canBegin(long time) {
        return time % PERIOD == 0;
    }

    @Override
    protected boolean tick() {
        if (closing < 0 && !canBegin(middle().getWorld().getGameTime())) return false;
        closing++;
        if (closing == 0) {
            her.effects.show(LIDS, TICKS);
            her.perch("perch_blink", StrixMoves.BLINK);
            play(WHOOSH, 1.2f, 0.5f);
        }
        if (closing == DARK_AT) swap.run();
        return closing >= TICKS;
    }

    @Override
    protected void onClose() {
        her.effects.hide(LIDS);
    }
}
