package de.erethon.aether.creature.boss;

import de.erethon.hecate.combat.DodgeLimits;
import de.erethon.hecate.ui.OmenBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;

/**
 * She wakes figures in the wall with her stare and lets them fight. From her perch she only gazes. Whoever has lost the
 * trial of this hall fights with a handicap until it is over.
 */
final class StrixWard extends StrixSection {

    enum Handicap {
        NONE(null),
        /** Ink runs over the picture. */
        INK("aether.strix.ink"),
        /** Everybody can only dodge once before they have to wait. */
        CHAINS("aether.strix.chains");

        private final String text;

        Handicap(String text) {
            this.text = text;
        }
    }

    private static final Key INK = Key.key("aether", "strix_ink");
    private static final Key CHAIN = Key.key("block.chain.place");
    private static final Key STARE = Key.key("entity.guardian.attack");

    /** Between two figures that wake. */
    private static final int NEXT_WAKES = 50;
    private static final int STARE_TICKS = 16;
    /** She only turns a little on her perch, the rest is up to her head. */
    private static final float TURNS = 35;
    private static final int EXPLAINS = 120;
    /** Who comes back to the fight must not be without the handicap. */
    private static final int AGAIN = 20;
    private static final int REST = 40;

    private final List<Integer> figures;
    private final List<Integer> gazes;
    private final Handicap handicap;
    private int rest;

    /**
     * @param figures angles of the niches whose figures wake, one after the other
     * @param gazes   when she gazes, in ticks from the beginning
     */
    StrixWard(@NotNull StrixBoss her, @NotNull List<Integer> figures, @NotNull List<Integer> gazes, @NotNull Handicap handicap) {
        super(her);
        this.figures = figures;
        this.gazes = gazes;
        this.handicap = handicap;
        for (int i = 0; i < figures.size(); i++) {
            int figure = figures.get(i), at = 1 + i * NEXT_WAKES;
            later(at, () -> turnTo(figure));
            later(at + StrixMoves.WAKE_AT, () -> wake(figure));
        }
        later(1 + figures.size() * NEXT_WAKES, () -> her.face(0));
        for (int gaze : gazes) later(gaze, () -> {
            if (!isWon()) her.gazeFromPerch();
        });
    }

    private void turnTo(int figure) {
        her.face(figure < 180 ? -TURNS : TURNS);
        her.perch("perch_wake", StrixMoves.WAKE);
    }

    private void wake(int figure) {
        Location niche = StrixHalls.at(middle(), figure, StrixHalls.NICHE_RADIUS);
        her.rays().stare(her.eyes(), niche.clone().add(0, 3, 0), STARE_TICKS);
        play(niche, STARE, 2.5f, 0.6f);
        StrixGuardian guardian = her.niches().guardian(figure);
        if (guardian != null) guardian.wake();
    }

    @Override
    protected boolean tick() {
        if (handicap != Handicap.NONE) hinder();
        if (age() <= EXPLAINS) {
            her.omen.show(Component.translatable(handicap == Handicap.NONE ? "aether.strix.wakes" : handicap.text), OmenBar.Mood.DANGER, 1 - (double) age() / EXPLAINS);
        }
        if (!isWon()) return false;
        // Whoever has just won gets a moment to breathe.
        return ++rest >= REST;
    }

    private boolean isWon() {
        return age() > figures.size() * NEXT_WAKES && !fights();
    }

    private boolean fights() {
        return figures.stream().map(her.niches()::guardian).filter(Objects::nonNull).anyMatch(StrixGuardian::fights);
    }

    private void hinder() {
        if (handicap == Handicap.INK) {
            her.effects.show(INK);
            return;
        }
        if (age() == 1) play(CHAIN, 1.5f, 0.6f);
        if (age() % AGAIN == 1) players().forEach(player -> DodgeLimits.set(player, 1, her.getBukkitEntity()));
    }

    @Override
    protected void onClose() {
        // Nobody takes it along into the next hall.
        her.gaze().clear();
        her.effects.hide(INK);
        if (handicap == Handicap.CHAINS) for (Player player : her.everybody()) DodgeLimits.lift(player);
        her.face(0);
    }
}
