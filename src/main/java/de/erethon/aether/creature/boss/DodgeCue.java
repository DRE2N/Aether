package de.erethon.aether.creature.boss;

import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Color;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Tells one player when to roll through a blow that they cannot walk away from: a bright ring closes around them with
 * three beats. The third one means now, and whoever reacts to it has still time enough.
 */
final class DodgeCue {

    /** Ticks before the blow at which it begins. */
    static final int TICKS = 36;
    static final int BEAT = 12;
    /** From then on a roll lasts until the blow, see evadeTicks of Hecate. */
    static final int NOW = 12;
    /** Ticks before the blow at which the ring has closed. */
    private static final int CLOSED = 6;
    private static final double WIDE = 5.5;
    private static final double TIGHT = 0.9;
    static final Color LIGHT = Color.fromRGB(0x5CF2FF);
    private static final Key NOTE = Key.key("block.note_block.bell");

    private final Player player;
    private final Telegraph ring;
    private int left;

    /** @param left ticks until the blow */
    DodgeCue(@NotNull LivingEntity boss, @NotNull Player player, int left) {
        this(boss, player, left, left);
    }

    /** @param lasting ticks until it is gone at the latest, for a blow whose time can still change, see {@link #retime} */
    DodgeCue(@NotNull LivingEntity boss, @NotNull Player player, int left, int lasting) {
        this.player = player;
        this.left = left;
        // Nobody else sees it, or they would roll as well.
        ring = Telegraph.circle(player.getLocation(), radius(left)).by(boss).aura().alliesOnly().style(TelegraphStyle.SCOPE).color(LIGHT)
                .follow(player).lasting(Math.max(1, lasting)).show();
        beat();
    }

    static double radius(int left) {
        return TIGHT + (WIDE - TIGHT) * Math.clamp((double) (left - CLOSED) / (TICKS - CLOSED), 0, 1);
    }

    static boolean isNow(int left) {
        return left <= NOW;
    }

    /** @return whether it is over */
    boolean tick() {
        left--;
        if (left > 0) beat();
        ring.radius(radius(left));
        return left <= 0;
    }

    /** The blow comes at another time than it looked like, for example because the player runs away from it. It replaces {@link #tick}. */
    void retime(int left) {
        int next = Math.ceilDiv(left, BEAT) * BEAT;
        boolean passes = left > 0 && next < this.left;
        this.left = left;
        if (passes) note();
        ring.radius(radius(left));
    }

    int left() {
        return left;
    }

    private void beat() {
        if (left % BEAT == 0 && left <= TICKS) note();
    }

    private void note() {
        player.playSound(Sound.sound(NOTE, Sound.Source.HOSTILE, 1.4f, isNow(left) ? 2 : 1), Sound.Emitter.self());
    }

    void close() {
        ring.close();
    }
}
