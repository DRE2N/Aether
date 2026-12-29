package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.Locale;

import static de.erethon.aether.creature.boss.BossMove.Purpose.*;

/** What the {@link GildedBoss} can do in each of his bodies. The animations are made for exactly these ticks. */
final class GildedMoves {

    // Distances are for a model of the normal size. It is drawn 1.3 times as large, so 5.4 are 7 blocks.
    static final BossForm STATUE = BossForm.of("gilded_statue",
                    BossMove.of("wide", 60, 0, 5.4, 28, Strike.sweep(34, 5.4, 170, 0.4)).often(3),
                    BossMove.of("cleave", 84, 0, 6, 32, Strike.line(42, 6.9, 2.3, 0.65)),
                    BossMove.of("backhand", 42, 0, 4.2, 0, Strike.behind(16, 4.2, 160, 0.3)).only(BEHIND),
                    BossMove.of("stomp", 54, 0, 4.2, 0, Strike.circle(28, 4.2, 0, 0.4)).only(CROWD),
                    BossMove.of("thrust", 56, 4.6, 10.8, 20, Strike.line(26, 6.2, 1.9, 0.45)).dash(21, 27, 0.75).tramples().against(PUNISH).often(3),
                    BossMove.of("turn", 48, 0, 0, 18).dash(18, 29, 0.8).homewards().only(CORNERED).often(4).rests(240),
                    BossMove.of("four", 176, 0, 5.4, 28, Strike.sweep(34, 5.4, 170, 0.4), Strike.sweep(54, 5.4, 170, 0.4), Strike.circle(80, 5.4, 0, 0.4), Strike.line(126, 6.9, 2.3, 0.65))
                            .aims(37, 49).aims(84, 115).charged().often(1).rests(500))
            .walks(0.85, 2.7, 6).pauses(30).staggers(90).sounds("minecraft:item.mace.smash_air", "minecraft:entity.iron_golem.attack");

    static final BossForm RIFT = BossForm.of("gilded_rift",
                    BossMove.of("wide", 52, 0, 5.4, 24, Strike.sweep(29, 5.4, 170, 0.4)).often(3),
                    BossMove.of("cleave", 76, 0, 6, 30, Strike.line(40, 6.9, 2.3, 0.65)),
                    BossMove.of("backhand", 38, 0, 4.2, 0, Strike.behind(16, 4.2, 160, 0.3)).only(BEHIND),
                    BossMove.of("stomp", 50, 0, 4.2, 0, Strike.circle(28, 4.2, 0, 0.4)).only(CROWD),
                    BossMove.of("thrust", 50, 4.6, 10.8, 18, Strike.line(24, 6.2, 1.9, 0.45)).dash(19, 25, 0.75).tramples().against(PUNISH).often(3),
                    BossMove.of("turn", 46, 0, 0, 18).dash(18, 29, 0.8).homewards().only(CORNERED).often(4).rests(140),
                    BossMove.of("four", 160, 0, 5.4, 24, Strike.sweep(29, 5.4, 170, 0.4), Strike.sweep(46, 5.4, 170, 0.4), Strike.circle(70, 5.4, 0, 0.4), Strike.line(110, 6.9, 2.3, 0.65))
                            .aims(32, 42).aims(74, 100).charged().often(1).rests(500),
                    BossMove.of("cast", 40, 0, 0, 14).often(0))
            .walks(1, 2.7, 7).pauses(24).staggers(90).sounds("minecraft:item.mace.smash_air", "minecraft:entity.iron_golem.attack");

    /** While he hovers he only knows magic. These are for the time on the ground, where he fights with his huge hands. */
    static final BossForm SUN = BossForm.of("gilded_sun",
                    BossMove.of("fist", 72, 2.6, 8, 20, Strike.circle(28, 2.6, 5.5, 0.4), Strike.circle(46, 2.6, 5.5, 0.4)).aims(31, 39).often(3),
                    BossMove.of("sweep", 66, 0, 7, 24, Strike.sweep(32, 8, 190, 0.35)),
                    BossMove.of("clap", 76, 1.5, 8, 27, Strike.line(36, 8, 2.8, 0.5)),
                    BossMove.of("slam", 60, 0, 3.6, 0, Strike.circle(28, 4.4, 0, 0.4)),
                    // It only takes hold of somebody, see GildedBoss.
                    BossMove.of("grab", 62, 0, 5, 19, Strike.circle(26, 2, 3.5, 0)).often(0),
                    BossMove.of("recoil", 50, 0, 0, 0).often(0))
            .walks(0.95, 2.7, 6.5f).pauses(22).staggers(200).sounds("minecraft:item.mace.smash_air", "minecraft:entity.iron_golem.attack");

    /** What he does in the middle of the hall in his second body. */
    enum Rite { JUDGEMENT, CONSECRATION, TIDE }

    /** How far the hall reaches from its middle. */
    static final double HALL = 23;
    /** The rings of the tide in their order, counted from the middle. */
    static final List<Integer> TIDE_OUT = List.of(0, 1, 2, 3);
    static final List<Integer> TIDE_BACK = TIDE_OUT.reversed();
    static final List<Integer> TIDE_BOTH_WAYS = List.of(0, 1, 2, 3, 2, 1, 0);

    /** For that long one of the great powers has the hall for itself, and then the small ones have it. */
    static final int GREAT_TICKS = 120;
    static final int SMALL_TICKS = 120;

    /** What a crystal can give him. Each has a creature called Gilded_Crystal_ and its name. */
    enum Power {
        CROSS(true), TIDE(true), SCALES(true), SPEARS(false), SEAL(false), BURDEN(false);

        private final boolean great;

        Power(boolean great) {
            this.great = great;
        }

        /** Whether it goes through the whole hall. */
        boolean isGreat() {
            return great;
        }

        String creature() {
            String name = name().toLowerCase(Locale.ROOT);
            return "Gilded_Crystal_" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
        }
    }

    /** Seal and burden never come together, because both send the players away from where they stand. */
    record Round(List<Power> powers, int ticks) {
        /** After the last one it begins again. */
        static Round of(int number) {
            return ROUNDS.get(number % ROUNDS.size());
        }
    }

    static final List<Round> ROUNDS = List.of(
            new Round(List.of(Power.CROSS, Power.SEAL), 800),
            new Round(List.of(Power.TIDE, Power.SPEARS), 800),
            new Round(List.of(Power.SCALES, Power.BURDEN), 800),
            new Round(List.of(Power.CROSS, Power.TIDE), 800));

    /** The hall is divided into rings of the same width. */
    static Blasts.Area tideRing(Location middle, int ring) {
        double width = HALL / TIDE_OUT.size();
        return ring == 0 ? Blasts.Area.circle(middle, width) : Blasts.Area.ring(middle, ring * width, (ring + 1) * width);
    }

    /** Everything on one side of a line through the middle. */
    static Blasts.Area half(Location middle, Vector line) {
        Vector side = new Vector(-line.getZ(), 0, line.getX()).multiply(HALL / 2);
        return Blasts.Area.across(middle.clone().add(side), line, 2 * HALL, HALL);
    }

    private GildedMoves() {
    }
}
