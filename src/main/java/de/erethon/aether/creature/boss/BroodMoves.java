package de.erethon.aether.creature.boss;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;

/** What the {@link BroodmotherBoss} can do, and where things are in her nest. The animations are made for exactly these ticks. */
final class BroodMoves {

    /** Her brood is on her back until the last part of the fight. */
    static final BossForm BROODING = form("broodmother");
    static final BossForm SPENT = form("broodmother_spent");

    // Distances are for a model of the normal size. She is drawn 1.4 times as large, so 5 are 7 blocks.
    private static BossForm form(String model) {
        return BossForm.of(model,
                        BossMove.of("bite", 56, 0, 4.6, 20, Strike.sweep(26, 4.8, 110)).often(3).then(34, "snap"),
                        BossMove.of("snap", 50, 0, 6, 8, Strike.line(18, 5, 1.9)).dash(12, 18, 0.35).often(0),
                        BossMove.of("sting", 98, 2.4, 7, 30, Strike.line(40, 7.2, 2)).charged().often(2).rests(160),
                        BossMove.of("stomp", 58, 0, 3.6, 0, Strike.circle(24, 4, 0)).often(0).rests(110),
                        // What these do is in BroodmotherBoss.
                        BossMove.of("web", 66, 0, 30, 24).often(0),
                        BossMove.of("venom", 62, 0, 30, 20).often(0),
                        // After her great attacks she lies there for a while.
                        BossMove.of("splash", 72, 0, 0, 0).often(0).opening(),
                        BossMove.of("dizzy", 60, 0, 0, 0).often(0).opening())
                .walks(1, 2.9, 7).pauses(24).staggers(80).sounds("minecraft:entity.ravager.attack", "minecraft:entity.spider.hurt");
    }

    /** Frames of the animations of her great attacks. */
    static final int CLIMB = 40;
    /** Until then she has found the wall with all feet, and until HIGH she is where she hangs. */
    static final int ON_WALL = 10;
    static final int HIGH = 30;
    static final int LEAP = 26;
    /** The frame at which she jumps off the wall. The turn to the arena takes that many ticks after it. */
    static final int LEAP_OFF = 6;
    static final int LEAP_TURN = 14;
    /** Backwards from the ground to the next wall. */
    static final int BOUND = 24;
    static final int BOUND_OFF = 8;
    static final int BOUND_FLIGHT = 14;
    static final int WHIRL_WIND = 100;
    static final int WHIRL_AGAIN_WIND = 50;
    static final int WAVES = 6;
    static final int WAVE_GAP = 10;
    static final int HOP = 24;
    static final int HOP_OFF = 7;
    static final int HOP_FLIGHT = 12;

    /** How far the nest reaches from its middle. */
    static final double NEST = 21;
    /** Three walls to climb and three places for eggs between them. The ways in lie at 0 and 180 degrees. */
    static final List<Integer> WALLS = List.of(90, 210, 330);
    static final List<Integer> CLUTCHES = List.of(30, 150, 270);
    static final double CLUTCH_RADIUS = 17.5;
    /** So many eggs fit into each of these places. */
    static final int EGGS_PER_CLUTCH = 4;
    /** From the middle of the nest to where she spins for the second time. */
    static final double ASIDE = 6;

    /** From her head to the end of her abdomen, which is as high as that. In blocks, seen from her middle. */
    private static final double FRONT = 3, BACK = 8, SIDE = 2.3, TOP = 7.5;

    /** @return a box around her and all of her long body, whichever way she looks */
    static AABB hitBox(Vec3 place, float yaw, AABB body) {
        double x = -Math.sin(Math.toRadians(yaw)), z = Math.cos(Math.toRadians(yaw)), middle = (FRONT - BACK) / 2, length = (FRONT + BACK) / 2;
        double wide = Math.abs(x) * length + Math.abs(z) * SIDE, deep = Math.abs(z) * length + Math.abs(x) * SIDE;
        Vec3 center = place.add(x * middle, 0, z * middle);
        return body.minmax(new AABB(center.x - wide, place.y, center.z - deep, center.x + wide, place.y + TOP, center.z + deep));
    }

    static Vector way(double degrees) {
        return new Vector(Math.cos(Math.toRadians(degrees)), 0, Math.sin(Math.toRadians(degrees)));
    }

    static Location at(Location middle, double degrees, double radius) {
        return middle.clone().add(way(degrees).multiply(radius));
    }

    /** The places for the eggs of one clutch, around its middle. */
    static List<Location> eggs(Location nest) {
        return IntStream.range(0, EGGS_PER_CLUTCH).mapToObj(i -> at(nest, 45 + 360.0 * i / EGGS_PER_CLUTCH, 1.8)).toList();
    }

    /** How many eggs she lays at once. */
    static int clutch(int phase) {
        return phase >= 3 ? 2 : 1;
    }

    /** How often she jumps in one great attack. */
    static int jumps(int phase) {
        return phase >= 5 ? 4 : phase >= 3 ? 3 : 2;
    }

    /** @return ticks until she jumps on somebody again, so that nobody can count along */
    static int nextJump(int usual, RandomGenerator random) {
        return (int) Math.round(usual * random.nextDouble(0.6, 1.4));
    }

    /** An egg knocks for that many ticks before it hatches. */
    static final int KNOCKS = 80;
    private static final double GLOWS_AT = 0.35;

    /** @return 1 while an egg of that age is dull, 2 while it glows and 3 while it knocks */
    static int ripeness(int age, int ripe) {
        return age >= ripe - KNOCKS ? 3 : age >= ripe * GLOWS_AT ? 2 : 1;
    }

    /**
     * Whether a place is safe from the spikes of the whirl behind a rock, both seen from where she spins.
     *
     * @param half of the width that hides somebody at the rock itself. The shadow gets wider behind it.
     */
    static boolean hides(Vector rock, double half, Vector place) {
        double far = Math.hypot(rock.getX(), rock.getZ());
        double along = (place.getX() * rock.getX() + place.getZ() * rock.getZ()) / far;
        double aside = Math.abs(place.getX() * rock.getZ() - place.getZ() * rock.getX()) / far;
        return along > far && aside <= half * along / far;
    }

    /** A rock of the ceiling and where it falls. */
    record Rock(Boulders.Size size, Location place) {
    }

    private static final List<Boulders.Size> SIZES = List.of(Boulders.Size.LARGE, Boulders.Size.LARGE, Boulders.Size.MEDIUM, Boulders.Size.SMALL, Boulders.Size.SMALL);
    private static final double NEAREST_ROCK = 9.5;
    private static final double FARTHEST_ROCK = 14.5;
    /** As seen from the middle, so that no rock stands in the shadow of another. */
    private static final double ROCKS_APART = 38;
    /** She has to fit between them. */
    private static final double GAP = 4;

    /**
     * Rocks of all sizes, somewhere in the nest, but never on eggs, on her or so close to each other that nobody gets through.
     *
     * @param her where she lies when they fall
     */
    static List<Rock> rocks(Location middle, Location her, RandomGenerator random) {
        List<Rock> best = List.of();
        for (int tries = 0; tries < 40 && best.size() < SIZES.size(); tries++) {
            List<Rock> rocks = new ArrayList<>();
            List<Double> angles = new ArrayList<>();
            for (Boulders.Size size : SIZES) {
                for (int i = 0; i < 40; i++) {
                    double angle = random.nextDouble(360);
                    // The middle of a block, or the rock would not be round.
                    Location place = at(middle, angle, random.nextDouble(NEAREST_ROCK, FARTHEST_ROCK));
                    place = new Location(place.getWorld(), Math.floor(place.getX()) + 0.5, middle.getY(), Math.floor(place.getZ()) + 0.5);
                    if (angles.stream().anyMatch(other -> Math.abs(Math.IEEEremainder(angle - other, 360)) < ROCKS_APART) || !isFree(middle, her, rocks, size, place)) continue;
                    rocks.add(new Rock(size, place));
                    angles.add(angle);
                    break;
                }
            }
            if (rocks.size() > best.size()) best = rocks;
        }
        return best;
    }

    private static boolean isFree(Location middle, Location her, List<Rock> rocks, Boulders.Size size, Location place) {
        if (away(place, her) < size.radius() + 5) return false;
        for (int clutch : CLUTCHES) if (away(place, at(middle, clutch, CLUTCH_RADIUS)) < size.impact() + 2.5) return false;
        return rocks.stream().allMatch(other -> away(place, other.place()) >= size.radius() + other.size().radius() + GAP);
    }

    private static double away(Location one, Location other) {
        return Math.hypot(one.getX() - other.getX(), one.getZ() - other.getZ());
    }

    /** Where she spins for the second time: anywhere around the middle, but not in a rock. */
    static Location aside(Location middle, List<Location> rocks, RandomGenerator random) {
        List<Location> places = new ArrayList<>(IntStream.range(0, 16).mapToObj(i -> at(middle, i * 22.5, ASIDE)).toList());
        Collections.shuffle(places, random);
        // The first of those that are best. Everything from that distance on is as good as any other.
        return places.stream().max(Comparator.comparingDouble(place -> Math.min(8, rocks.stream().mapToDouble(rock -> away(place, rock)).min().orElse(8)))).orElseThrow();
    }

    private BroodMoves() {
    }
}
