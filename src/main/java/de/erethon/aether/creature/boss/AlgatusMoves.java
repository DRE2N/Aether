package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.stream.IntStream;

/** What the {@link AlgatusBoss} can do, and where things are in his tomb. The animations are made for exactly these ticks. */
final class AlgatusMoves {

    static final BossForm ALGATUS = BossForm.of("algatus",
                    // What these do is in AlgatusBoss.
                    BossMove.of("raise", 96, 0, 40, 20).often(0),
                    BossMove.of("chains", 56, 0, 40, 16).often(0),
                    BossMove.of("bolts", 84, 0, 40, 60).often(0),
                    BossMove.of("discharge", 206, 0, 40, 0).often(0))
            .walks(0.8, 7, 7).pauses(20).staggers(80);

    static final BossForm SKARUL = BossForm.of("skarul",
                    BossMove.of("scream", 56, 0, 6, 14, Strike.sweep(24, 6, 180, 0)).often(3).rests(90),
                    BossMove.of("floor", 170, 0, 40, 0).often(0),
                    BossMove.of("rain", 96, 0, 40, 20).often(0),
                    BossMove.of("bond", 24, 0, 40, 10).often(0))
            .walks(1.1, 2.6, 8).pauses(18).staggers(80);

    /** Frames of the animations at which something happens. */
    static final int GRAVES_MARKED = 20;
    static final int KNIGHTS_RISE = 50;
    static final int CHAINS_THROWN = 24;
    /** Two each time the orb flares up. */
    static final List<Integer> SHOTS = List.of(24, 28, 40, 44, 56, 60);
    static final int DISCHARGE_FROM = 20;
    static final int DISCHARGE_UNTIL = 180;
    static final int DISCHARGE_GAP = 10;
    static final int WAVE_AT = 184;
    static final int FLOOR_BURNS = 100;
    static final int FLOOR_UNTIL = 160;
    static final int RAIN_FROM = 20;
    static final int RAIN_COUNT = 20;
    static final int RAIN_GAP = 2;
    static final int RAIN_FALLS = 60;
    static final int RAIN_FALL_GAP = 6;
    static final int BOND_AT = 10;

    /** In blocks. */
    static final double DISCHARGE_RADIUS = 8;
    static final double WAVE_RADIUS = 13;
    static final double ARENA = 19;
    static final double KNIGHT_RING = 14;
    static final double TOMB_RADIUS = 11.5;
    /** Degrees of the six tomb slabs, 0 is towards +x and 90 towards +z. */
    static final List<Integer> TOMBS = List.of(35, 90, 145, 215, 270, 325);
    /** Whoever has the feet that high above the floor is above the flames. A slab is one block high. */
    private static final double ABOVE_FLAMES = 0.9;

    static Location at(Location middle, double degrees, double radius) {
        double angle = Math.toRadians(degrees);
        return middle.clone().add(new Vector(Math.cos(angle), 0, Math.sin(angle)).multiply(radius));
    }

    /** Places evenly on a ring, none of them straight along an axis. */
    static List<Location> ring(Location middle, int count, double radius) {
        return IntStream.range(0, count).mapToObj(i -> at(middle, (i + 0.5) * 360 / count, radius)).toList();
    }

    /** Whether the burning floor reaches somebody whose feet are that high above it. */
    static boolean burns(double above) {
        return above < ABOVE_FLAMES;
    }

    private AlgatusMoves() {
    }
}
