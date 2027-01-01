package de.erethon.aether.creature.boss;

import net.kyori.adventure.key.Key;

import static de.erethon.aether.creature.boss.BossMove.Purpose.*;

/** What each of the {@link TwinsBoss twins} can do. The animations are made for exactly these ticks. */
final class TwinsMoves {

    static final BossForm OREN = BossForm.of("twin_oren",
                    BossMove.of("slash", 52, 0, 6.5, 27, Strike.sweep(32, 5.6, 200)).then(40, "backhand").often(3),
                    BossMove.of("backhand", 44, 0, 5, 9, Strike.sweep(13, 5.6, 210)).then(26, "slam", "thrust").against(BEHIND),
                    BossMove.of("slam", 68, 0, 6.5, 33, Strike.line(37, 6.6, 2.4), Strike.circle(38, 2.8, 5).part(0.5)),
                    BossMove.of("thrust", 50, 4, 11, 23, Strike.line(25, 6.8, 1.8)).dash(22, 27, 0.95).against(PUNISH).often(3),
                    BossMove.of("wheel", 66, 0, 5, 20, Strike.circle(27, 5.4, 0), Strike.circle(36, 5.4, 0), Strike.circle(44, 5.4, 0)).dash(26, 44, 0.12).against(CROWD))
            .walks(0.9, 2.8, 7).pauses(34).staggers(90).sounds("aether:twins.oren.swing", "aether:twins.oren.hit").sight(Key.key("aether", "twins_waking"))
            // The water always shows the world of the other one.
            .reflects(0xBFD2E6);

    static final BossForm IVA = BossForm.of("twin_iva",
                    BossMove.of("flurry", 66, 0, 5.5, 38, Strike.sweep(12, 4.6, 170).part(0.45), Strike.sweep(20, 4.8, 170).part(0.45), Strike.line(42, 5.2, 2.6)).dash(10, 21, 0.14).then(52, "dash").often(3),
                    BossMove.of("snip", 58, 2, 7.5, 27, Strike.line(30, 5.8, 3)).dash(27, 31, 0.5),
                    BossMove.of("dash", 44, 4, 15, 17, Strike.line(21, 3.4, 3), Strike.line(23, 3.4, 3)).dash(18, 25, 1.35).then(30, "flurry", "whirl").against(PUNISH).often(3),
                    BossMove.of("whirl", 64, 0, 4.5, 16, Strike.circle(20, 4.7, 0), Strike.circle(30, 4.7, 0), Strike.circle(42, 4.7, 0)).dash(20, 44, 0.2).against(CROWD),
                    BossMove.of("needles", 50, 6, 18, 21, Strike.sweep(22, 15, 38)))
            .walks(1.3, 2.5, 11).pauses(16).staggers(80).sounds("aether:twins.iva.swing", "aether:twins.iva.hit").sight(Key.key("aether", "twins_hollow")).reflects(0xE0301F);

    private TwinsMoves() {
    }
}
