package de.erethon.aether.creature.boss;

import java.util.List;
import java.util.Locale;

import static de.erethon.aether.creature.boss.BossMove.Purpose.*;

/** What the {@link GildedBoss} can do in each of his bodies. The animations are made for exactly these ticks. */
final class GildedMoves {

    // Distances are for a model of the normal size. It is drawn 1.3 times as large, so 5.4 are 7 blocks.
    static final BossForm STATUE = BossForm.of("gilded_statue",
                    BossMove.of("wide", 60, 0, 5.4, 28, Strike.sweep(34, 5.4, 200, 0.4)).often(3),
                    BossMove.of("cleave", 84, 0, 6, 32, Strike.line(42, 6.9, 2.3, 0.65)),
                    BossMove.of("backhand", 42, 0, 4.2, 0, Strike.behind(16, 4.2, 210, 0.3)).only(BEHIND),
                    BossMove.of("stomp", 54, 0, 4.2, 0, Strike.circle(28, 4.2, 0, 0.4)).only(CROWD),
                    BossMove.of("thrust", 56, 4.6, 10.8, 20, Strike.lunge(26, 3.8, 6.2, 1.9, 0.45)).dash(21, 27, 0.75).against(PUNISH).often(3),
                    BossMove.of("turn", 48, 0, 0, 18).dash(18, 29, 0.8).homewards().only(CORNERED).often(4).rests(240),
                    BossMove.of("four", 176, 0, 5.4, 28, Strike.sweep(34, 5.4, 200, 0.4), Strike.sweep(54, 5.4, 200, 0.4), Strike.circle(80, 5.4, 0, 0.4), Strike.line(126, 6.9, 2.3, 0.65))
                            .aims(37, 49).aims(84, 115).often(1).rests(500))
            .walks(0.85, 2.7, 6).pauses(30).staggers(90).sounds("minecraft:item.mace.smash_air", "minecraft:entity.iron_golem.attack");

    static final BossForm RIFT = BossForm.of("gilded_rift",
                    BossMove.of("wide", 52, 0, 5.4, 24, Strike.sweep(29, 5.4, 200, 0.4)).often(3),
                    BossMove.of("cleave", 76, 0, 6, 30, Strike.line(40, 6.9, 2.3, 0.65)),
                    BossMove.of("backhand", 38, 0, 4.2, 0, Strike.behind(16, 4.2, 210, 0.3)).only(BEHIND),
                    BossMove.of("stomp", 50, 0, 4.2, 0, Strike.circle(28, 4.2, 0, 0.4)).only(CROWD),
                    BossMove.of("thrust", 50, 4.6, 10.8, 18, Strike.lunge(24, 3.8, 6.2, 1.9, 0.45)).dash(19, 25, 0.75).against(PUNISH).often(3),
                    BossMove.of("turn", 46, 0, 0, 18).dash(18, 29, 0.8).homewards().only(CORNERED).often(4).rests(140),
                    BossMove.of("four", 160, 0, 5.4, 24, Strike.sweep(29, 5.4, 200, 0.4), Strike.sweep(46, 5.4, 200, 0.4), Strike.circle(70, 5.4, 0, 0.4), Strike.line(110, 6.9, 2.3, 0.65))
                            .aims(32, 42).aims(74, 100).often(1).rests(500),
                    BossMove.of("cast", 40, 0, 0, 14).often(0))
            .walks(1, 2.7, 7).pauses(24).staggers(90).sounds("minecraft:item.mace.smash_air", "minecraft:entity.iron_golem.attack");

    static final BossForm SUN = BossForm.of("gilded_sun").staggers(200).sounds(null, "minecraft:entity.iron_golem.attack");

    /** What a crystal can give him. Each has a creature called Gilded_Crystal_ and its name. */
    enum Power {
        BROOD, SPEARS, CROSS, SEAL, BURDEN;

        String creature() {
            String name = name().toLowerCase(Locale.ROOT);
            return "Gilded_Crystal_" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
        }
    }

    /**
     * @param substitute stands in for the brood where nobody lends him enemies
     * @param together   whether the powers go on at the same time or take turns
     */
    record Round(List<Power> powers, Power substitute, boolean together, int ticks) {
        List<Power> powers(boolean helpers) {
            return helpers ? powers : powers.stream().map(power -> power == Power.BROOD ? substitute : power).toList();
        }

        static Round of(int number) {
            return ROUNDS.get(Math.min(number, ROUNDS.size() - 1));
        }
    }

    static final List<Round> ROUNDS = List.of(
            new Round(List.of(Power.BROOD, Power.SPEARS, Power.CROSS), Power.SEAL, false, 1200),
            new Round(List.of(Power.BROOD, Power.SEAL, Power.CROSS), Power.BURDEN, true, 1200),
            new Round(List.of(Power.BROOD, Power.SPEARS, Power.BURDEN), Power.CROSS, true, 900));

    private GildedMoves() {
    }
}
