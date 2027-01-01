package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;
import java.util.random.RandomGenerator;

import static de.erethon.aether.creature.boss.BossMove.Purpose.*;

/** What the {@link GildedBoss} can do in each of his bodies. The animations are made for exactly these ticks. */
final class GildedMoves {

    // Distances are for a model of the normal size. It is drawn 1.3 times as large, so 5.4 are 7 blocks.
    static final BossForm STATUE = BossForm.of("gilded_statue",
                    BossMove.of("wide", 60, 0, 5.4, 28, Strike.sweep(34, 5.4, 170)).often(3),
                    BossMove.of("cleave", 84, 0, 6, 32, Strike.line(42, 6.9, 2.3)).charged(),
                    BossMove.of("backhand", 42, 0, 4.2, 0, Strike.behind(16, 4.2, 160)).only(BEHIND),
                    BossMove.of("stomp", 54, 0, 4.2, 0, Strike.circle(28, 4.2, 0)).only(CROWD),
                    BossMove.of("thrust", 56, 4.6, 10.8, 20, Strike.line(26, 6.2, 1.9)).dash(21, 27, 0.75).tramples().charged().against(PUNISH).often(3),
                    BossMove.of("turn", 48, 0, 0, 18).dash(18, 29, 0.8).homewards().only(CORNERED).often(4).rests(240),
                    BossMove.of("four", 176, 0, 5.4, 28, Strike.sweep(34, 5.4, 170).part(0.6), Strike.sweep(54, 5.4, 170).part(0.6), Strike.circle(80, 5.4, 0).part(0.6), Strike.line(126, 6.9, 2.3))
                            .aims(37, 49).aims(84, 115).charged().often(1).rests(500))
            .walks(0.85, 2.7, 6).pauses(18).staggers(90).sounds("minecraft:item.mace.smash_air", "minecraft:entity.iron_golem.attack");

    static final BossForm RIFT = BossForm.of("gilded_rift",
                    BossMove.of("wide", 52, 0, 5.4, 24, Strike.sweep(29, 5.4, 170)).often(3),
                    BossMove.of("cleave", 76, 0, 6, 30, Strike.line(40, 6.9, 2.3)).charged(),
                    BossMove.of("backhand", 38, 0, 4.2, 0, Strike.behind(16, 4.2, 160)).only(BEHIND),
                    BossMove.of("stomp", 50, 0, 4.2, 0, Strike.circle(28, 4.2, 0)).only(CROWD),
                    BossMove.of("thrust", 50, 4.6, 10.8, 18, Strike.line(24, 6.2, 1.9)).dash(19, 25, 0.75).tramples().charged().against(PUNISH).often(3),
                    BossMove.of("turn", 46, 0, 0, 18).dash(18, 29, 0.8).homewards().only(CORNERED).often(4).rests(140),
                    BossMove.of("four", 160, 0, 5.4, 24, Strike.sweep(29, 5.4, 170).part(0.6), Strike.sweep(46, 5.4, 170).part(0.6), Strike.circle(70, 5.4, 0).part(0.6), Strike.line(110, 6.9, 2.3))
                            .aims(32, 42).aims(74, 100).charged().often(1).rests(500),
                    BossMove.of("cast", 40, 0, 0, 14).often(0))
            .walks(1, 2.7, 7).pauses(14).staggers(90).sounds("minecraft:item.mace.smash_air", "minecraft:entity.iron_golem.attack");

    /**
     * In his last body he only leads his hands, see {@link GildedHands}. None of these hits anybody, and the fight says when
     * they come. While he hovers he knows magic instead.
     */
    static final BossForm SUN = BossForm.of("gilded_sun",
                    BossMove.of("fist_r", 60, 0, 0, 20).often(0),
                    BossMove.of("fist_l", 60, 0, 0, 20).often(0),
                    BossMove.of("sweep_r", 60, 0, 0, 0).often(0),
                    BossMove.of("sweep_l", 60, 0, 0, 0).often(0),
                    BossMove.of("clap", 76, 0, 0, 24).often(0),
                    BossMove.of("slam", 60, 0, 0, 0).often(0),
                    BossMove.of("grab_r", 62, 0, 0, 30).often(0),
                    BossMove.of("grab_l", 62, 0, 0, 30).often(0),
                    BossMove.of("grip", 110, 0, 0, 0).often(0),
                    BossMove.of("recoil", 50, 0, 0, 0).often(0),
                    BossMove.of("three", 186, 0, 0, 96).often(0))
            .walks(0.95, 2.7, 6.5f).pauses(10).staggers(200).sounds("minecraft:item.mace.smash_air", "minecraft:entity.iron_golem.attack");

    // -- His great hands. Their distances are blocks in the world, whatever the size of the model.

    enum Side {
        RIGHT("r", "Gilded_Hand_Right"), LEFT("l", "Gilded_Hand_Left");

        private final String letter;
        private final String creature;

        Side(String letter, String creature) {
            this.letter = letter;
            this.creature = creature;
        }

        String creature() {
            return creature;
        }

        Side other() {
            return this == RIGHT ? LEFT : RIGHT;
        }

        /** 1 to his right, -1 to his left. */
        int sign() {
            return this == RIGHT ? 1 : -1;
        }
    }

    /**
     * An animation of a hand.
     *
     * @param follows   until that tick it stays with its target, and whoever moves after that is safe
     * @param lands     tick of its blow, or the last one that it lands, or 0 if it hits nobody
     * @param openFrom  from that tick it is stuck and can be hurt
     * @param openUntil until that one
     * @param back      from that tick it returns to his side
     */
    record HandMove(String animation, int ticks, int follows, int lands, int openFrom, int openUntil, int back) {

        private static HandMove shown(String animation, int ticks) {
            return new HandMove(animation, ticks, 0, 0, 0, 0, 0);
        }

        /** The same gesture as his own while he casts. */
        static HandMove sign(String spell) {
            return shown(spell, switch (spell) {
                case "spears", "seal" -> 40;
                case "sunset" -> 68;
                default -> 44;
            });
        }

        boolean isStrike() {
            return lands > 0 || openUntil > 0;
        }

        boolean isOpenAt(int frame) {
            return frame >= openFrom && frame < openUntil;
        }
    }

    static final HandMove HAMMER = new HandMove("hammer", 76, 32, 46, 0, 0, 56);
    static final HandMove FIST = new HandMove("fist", 86, 20, 32, 32, 72, 72);
    static final HandMove SWEEP = new HandMove("sweep", 86, 28, 42, 42, 72, 72);
    static final HandMove CLAP = new HandMove("clap", 104, 24, 40, 40, 90, 90);
    static final HandMove SLAM = new HandMove("slam", 70, 18, 28, 28, 58, 58);
    static final HandMove GRAB = new HandMove("grab", 62, 30, 40, 0, 0, 40);
    static final HandMove GRIP = new HandMove("grip", 110, 0, 0, 0, 110, 96);
    static final HandMove CRUSH = new HandMove("crush", 110, 28, 80, 0, 0, 90);
    static final HandMove HAND_RISE = HandMove.shown("rise", 84);
    static final HandMove HAND_LIFT = HandMove.shown("lift", 30);
    static final HandMove HAND_MEND = HandMove.shown("mend", 30);
    static final HandMove HAND_FALL = HandMove.shown("fall", 16);
    static final HandMove HAND_RECOIL = HandMove.shown("recoil", 50);
    static final HandMove HAND_STAGGER = new HandMove("stagger", 200, 0, 0, 0, 0, 186);

    /**
     * What one hand does in the combo: a fist, and then it lines up for the clap.
     *
     * @param pounds tick of its fist
     */
    record ThreeMove(HandMove hand, int huntsFrom, int huntsUntil, int pounds, int linesUpFrom) {
    }

    static final ThreeMove THREE_FIRST = new ThreeMove(new HandMove("three_first", 186, 96, 112, 112, 172, 172), 20, 40, 52, 72);
    static final ThreeMove THREE_SECOND = new ThreeMove(new HandMove("three_second", 186, 96, 112, 112, 172, 172), 40, 60, 72, 80);
    static final int THREE_LINED_UP = 96;

    /** The hand that is left acts faster by this share. */
    static final double HASTE = 0.15;
    static final int CROWD_SIZE = 2;
    /** He takes hold of somebody and strikes three times once each time, when that many ticks are left on the ground. */
    static final int GRAB_AT = 330;
    static final int THREE_AT = 430;
    /** An attack comes that much less often right after itself. */
    private static final double REPEATED = 0.25;

    /** What his hands can do on the ground. */
    enum Attack {
        FIST(3, false, 0), SWEEP(2, false, 0), SLAM(4, true, 0), CLAP(2.5, true, 1), GRAB(0, true, 0), THREE(0, true, 2);

        private final double weight;
        private final boolean both;
        private final int firstRound;

        Attack(double weight, boolean both, int firstRound) {
            this.weight = weight;
            this.both = both;
            this.firstRound = firstRound;
        }

        /** Whether it is gone as soon as one thread is cut. The hand that grabs somebody needs the other one to strike. */
        boolean needsBoth() {
            return both;
        }

        /** What he does meanwhile. */
        String body(Side side) {
            String name = name().toLowerCase(Locale.ROOT);
            return this == FIST || this == SWEEP || this == GRAB ? name + "_" + side.letter : name;
        }

        /**
         * @param up    how many hands still hang on their thread
         * @param crowd how many players stand close to him
         */
        boolean isPossible(int round, int up, int crowd) {
            return round >= firstRound && up >= (both ? 2 : 1) && (this != SLAM || crowd >= CROWD_SIZE);
        }

        /** @param left ticks until he wants to rise again */
        static Attack next(int round, int up, int crowd, int left, boolean grabbed, boolean combined, @Nullable Attack last, RandomGenerator random) {
            if (!combined && left <= THREE_AT && THREE.isPossible(round, up, crowd)) return THREE;
            if (!grabbed && left <= GRAB_AT && GRAB.isPossible(round, up, crowd)) return GRAB;
            List<Attack> possible = Arrays.stream(values()).filter(attack -> attack.weight > 0 && attack.isPossible(round, up, crowd)).toList();
            double roll = random.nextDouble() * possible.stream().mapToDouble(attack -> attack.weightAfter(last)).sum();
            for (Attack attack : possible) {
                roll -= attack.weightAfter(last);
                if (roll <= 0) return attack;
            }
            return possible.getLast();
        }

        private double weightAfter(@Nullable Attack last) {
            return this == last ? weight * REPEATED : weight;
        }
    }

    static int hammersIn(int round) {
        return round == 0 ? 1 : 2;
    }

    /** Whether both hammers go for the same player, one after the other. */
    static boolean sameTarget(int round) {
        return round >= 2;
    }

    static int fistsIn(int round) {
        return round == 0 ? 1 : 2;
    }

    /** From the beginning of one hammer to the next, or a little more once only great powers are left. */
    static final int HAMMER_PERIOD = GildedMoves.GREAT_TICKS + GildedMoves.SMALL_TICKS;
    /** Both hands show which of the great powers comes, and only then one of them is free. */
    static final int SIGN_TICKS = 44;

    /**
     * Whether it is time for a hammer. It belongs to the small powers. If there are none left, it comes after the sign of a
     * great one.
     *
     * @param step  ticks since the turn of the powers began
     * @param pause ticks at its beginning that belong to a great power
     * @param since ticks since the last hammer
     */
    static boolean isHammerTime(int step, int pause, boolean small, int since) {
        return since >= HAMMER_PERIOD && step == (small ? pause : SIGN_TICKS);
    }

    /** @param last when it was the turn of somebody, higher for later. 0 for never */
    static <T> @Nullable T nextInTurn(List<T> possible, ToIntFunction<T> last) {
        return possible.stream().min(Comparator.comparingInt(last)).orElse(null);
    }

    static final double SWEEP_RADIUS = 6.5;
    /** The hand reaches from 4.7 to 8.6 blocks around him. Whoever it does not touch is not hit. */
    static final double SWEEP_INNER = 4.25;
    static final double SWEEP_OUTER = 9.25;
    static final double SWEEP_DEGREES = 200;
    /** By then the hand lies on its edge where the arc begins. */
    static final int SWEEP_LAID = 14;
    private static final double SWEEP_MARGIN = 2;

    /** How much of the arc lies behind the hand, from 0 to 1. */
    static double sweepPart(int frame) {
        return Math.clamp((double) (frame - SWEEP.follows()) / (SWEEP.lands() - SWEEP.follows()), 0, 1);
    }

    /** Degrees from his front towards the side of the hand that sweeps. */
    static double sweepAngle(double part) {
        return SWEEP_DEGREES * (0.5 - part);
    }

    /**
     * @param forward how far somebody stands in front of him
     * @param aside   how far to the side of the hand that sweeps
     * @return whether it passes them between these two parts of the arc
     */
    static boolean sweeps(double forward, double aside, double before, double part) {
        double away = Math.hypot(forward, aside), angle = Math.toDegrees(Math.atan2(aside, forward));
        return away >= SWEEP_INNER && Strike.circle(0, SWEEP_OUTER, 0).hits(forward, aside)
                && angle <= sweepAngle(before) + SWEEP_MARGIN && angle >= sweepAngle(part) - SWEEP_MARGIN;
    }

    static Vector right(Vector front) {
        return new Vector(-front.getZ(), 0, front.getX());
    }

    /** This close to the middle of the hall the clap comes from his sides, otherwise along the wall. */
    private static final double CLAP_MIDDLE = 4;

    /** @return from the middle of a clap to the right hand, so that neither of them ends up in the wall */
    static Vector across(Location home, Location middle, Vector right) {
        Vector out = middle.toVector().subtract(home.toVector()).setY(0);
        if (out.length() <= CLAP_MIDDLE) return right.clone().setY(0).normalize();
        Vector along = right(out).normalize();
        return along.dot(right) < 0 ? along.multiply(-1) : along;
    }

    /** @return how far it is from a place to the wall of the hall, at least 1 */
    static double toWall(Location home, Location from, Vector way) {
        Vector there = from.toVector().subtract(home.toVector()).setY(0);
        double along = there.dot(way), inside = along * along - there.lengthSquared() + HALL * HALL;
        return Math.max(1, inside <= 0 ? 0 : Math.sqrt(inside) - along);
    }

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
    static final int SMALL_TICKS = 80;
    /** Without a great power in between a seal would come before the last one has broken. */
    static final int SMALL_ALONE_TICKS = 100;

    /** Ticks from one great power to the next, or from one turn of the small ones to the next if there is no great one. */
    static int turnTicks(boolean great, boolean small) {
        return great ? GREAT_TICKS + (small ? SMALL_TICKS : 0) : SMALL_ALONE_TICKS;
    }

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

    static final int FEWEST_CRYSTALS = 2;
    static final int MOST_CRYSTALS = 5;

    /** Small groups have to destroy two, and from four players on every second player brings one more. */
    static int crystalsFor(int players) {
        return Math.clamp(1 + players / 2, FEWEST_CRYSTALS, MOST_CRYSTALS);
    }

    static final int CRYSTAL_PLACES = 6;

    /**
     * @param index which of the crystals of this round
     * @param turn  how many rounds there were before
     * @return one of the places around the hall. They are far apart from each other, and elsewhere the next time
     */
    static int crystalPlace(int index, int crystals, int turn) {
        return (index * CRYSTAL_PLACES / crystals + turn) % CRYSTAL_PLACES;
    }

    /**
     * Seal and burden never come together, because both send the players away from where they stand.
     *
     * @param powers in the order in which larger groups get them. The first two are for everybody
     */
    record Round(List<Power> powers, int ticks) {
        List<Power> powersFor(int players) {
            return powers.subList(0, crystalsFor(players));
        }

        /** After the last one it begins again. */
        static Round of(int number) {
            return ROUNDS.get(number % ROUNDS.size());
        }
    }

    static final List<Round> ROUNDS = List.of(
            new Round(List.of(Power.CROSS, Power.SEAL, Power.SPEARS, Power.TIDE, Power.SCALES), 800),
            new Round(List.of(Power.TIDE, Power.SPEARS, Power.BURDEN, Power.SCALES, Power.CROSS), 800),
            new Round(List.of(Power.SCALES, Power.BURDEN, Power.SPEARS, Power.CROSS, Power.TIDE), 800),
            new Round(List.of(Power.CROSS, Power.TIDE, Power.SEAL, Power.SPEARS, Power.SCALES), 800));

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
