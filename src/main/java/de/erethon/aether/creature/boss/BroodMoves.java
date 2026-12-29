package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.util.Vector;

import java.util.List;

/** What the {@link BroodmotherBoss} can do, and where things are in her nest. The animations are made for exactly these ticks. */
final class BroodMoves {

    /** Her brood is on her back until the last part of the fight. */
    static final BossForm BROODING = form("broodmother");
    static final BossForm SPENT = form("broodmother_spent");

    // Distances are for a model of the normal size. She is drawn 1.4 times as large, so 5 are 7 blocks.
    private static BossForm form(String model) {
        return BossForm.of(model,
                        BossMove.of("bite", 56, 0, 4.6, 20, Strike.sweep(26, 4.8, 110, 0.35)).often(3).then(34, "snap"),
                        BossMove.of("snap", 50, 0, 6, 8, Strike.line(18, 5, 1.9, 0.3)).dash(12, 18, 0.35).often(0),
                        BossMove.of("sting", 98, 2.4, 7, 30, Strike.line(40, 7.2, 2, 0.6)).often(2).rests(160),
                        BossMove.of("stomp", 58, 0, 3.6, 0, Strike.circle(24, 4, 0, 0.3)).often(0).rests(110),
                        // What these do is in BroodmotherBoss.
                        BossMove.of("web", 66, 0, 30, 24).often(0),
                        BossMove.of("venom", 62, 0, 30, 20).often(0),
                        BossMove.of("call", 54, 0, 30, 10).often(0),
                        // After her great attacks she lies there for a while.
                        BossMove.of("splash", 72, 0, 0, 0).often(0).opening(),
                        BossMove.of("dizzy", 60, 0, 0, 0).often(0).opening())
                .walks(1, 2.9, 7).pauses(24).staggers(80).sounds("minecraft:entity.ravager.attack", "minecraft:entity.spider.hurt");
    }

    /** Frames of the animations of her great attacks. */
    static final int CLIMB = 56;
    /** Until then she has found the wall with all feet, and until HIGH she is where she hangs. */
    static final int ON_WALL = 13;
    static final int HIGH = 44;
    static final int LEAP = 34;
    /** The frame at which she jumps off the wall. The turn to the arena takes that many ticks after it. */
    static final int LEAP_OFF = 8;
    static final int LEAP_TURN = 20;
    static final int BOUND = 30;
    static final int BOUND_OFF = 9;
    static final int BOUND_FLIGHT = 20;
    static final int WHIRL_WIND = 100;
    static final int WHIRL_AGAIN_WIND = 50;
    static final int WAVES = 6;
    static final int WAVE_GAP = 10;
    static final int HOP = 24;
    static final int HOP_OFF = 7;
    static final int HOP_FLIGHT = 12;

    /** How far the nest reaches from its middle. */
    static final double NEST = 21;
    /** Three walls to climb, three places for eggs between them, and four for rocks. The ways in lie at 0 and 180 degrees. */
    static final List<Integer> WALLS = List.of(90, 210, 330);
    static final List<Integer> CLUTCHES = List.of(30, 150, 270);
    static final double CLUTCH_RADIUS = 17.5;
    static final List<Integer> ROCKS = List.of(45, 135, 225, 315);
    static final double ROCK_RADIUS = 12.5;

    static Vector way(double degrees) {
        return new Vector(Math.cos(Math.toRadians(degrees)), 0, Math.sin(Math.toRadians(degrees)));
    }

    static Location at(Location middle, double degrees, double radius) {
        return middle.clone().add(way(degrees).multiply(radius));
    }

    /** Eggs of one clutch, around its middle. */
    static List<Location> eggs(Location nest, int count) {
        return java.util.stream.IntStream.range(0, count).mapToObj(i -> at(nest, 45 + 360.0 * i / count, 1.8)).toList();
    }

    /** How many eggs she lays at once. */
    static int clutch(int phase) {
        return phase >= 5 ? 4 : phase >= 2 ? 3 : 2;
    }

    /** An egg knocks for that many ticks before it hatches. */
    static final int KNOCKS = 80;
    private static final double GLOWS_AT = 0.35;

    /** @return 1 while an egg of that age is dull, 2 while it glows and 3 while it knocks */
    static int ripeness(int age, int ripe) {
        return age >= ripe - KNOCKS ? 3 : age >= ripe * GLOWS_AT ? 2 : 1;
    }

    /** Whether a place is safe from the spikes of the whirl behind a rock, both seen from where she spins. */
    static boolean hides(Vector rock, Vector place) {
        double far = Math.hypot(rock.getX(), rock.getZ());
        double along = (place.getX() * rock.getX() + place.getZ() * rock.getZ()) / far;
        double aside = Math.abs(place.getX() * rock.getZ() - place.getZ() * rock.getX()) / far;
        return along > far && aside <= Boulders.HALF_SHADOW * along / far;
    }

    private BroodMoves() {
    }
}
