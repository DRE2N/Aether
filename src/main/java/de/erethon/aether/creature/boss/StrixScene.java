package de.erethon.aether.creature.boss;

import de.erethon.hecate.ui.OmenBar;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** A part in which nobody has to do anything: only what has been planned with {@link #at} happens. */
final class StrixScene extends StrixSection {

    private final int ticks;
    private @Nullable Component text;
    private OmenBar.Mood mood = OmenBar.Mood.DONE;

    StrixScene(@NotNull StrixBoss her, int ticks) {
        super(her);
        this.ticks = ticks;
    }

    StrixScene at(int tick, @NotNull Runnable what) {
        later(tick, what);
        return this;
    }

    /** What everybody reads meanwhile. */
    StrixScene says(@NotNull Component text, @NotNull OmenBar.Mood mood) {
        this.text = text;
        this.mood = mood;
        return this;
    }

    @Override
    protected boolean tick() {
        if (text != null) her.omen.show(text, mood, 1);
        return age() >= ticks;
    }
}
