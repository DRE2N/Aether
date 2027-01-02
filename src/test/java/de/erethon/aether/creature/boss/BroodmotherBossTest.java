package de.erethon.aether.creature.boss;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class BroodmotherBossTest {

    private static final double SIZE = 1.4;
    private final Location middle = new Location(null, 0, 0, 0);

    private static double away(Location a, Location b) {
        return a.toVector().distance(b.toVector());
    }

    @Test
    void shotsHitAllOfHerLongBodyWhicheverWaySheLooks() {
        Vec3 her = new Vec3(100, 64, -40);
        AABB legs = new AABB(98.2, 64, -41.8, 101.8, 69.2, -38.2);
        for (int yaw = -180; yaw <= 180; yaw += 15) {
            AABB box = BroodMoves.hitBox(her, yaw, legs);
            Vector way = BroodMoves.way(yaw + 90);
            for (double along : new double[]{2.9, 0, -4, -7.9}) {
                assertTrue(box.contains(her.add(way.getX() * along, 5, way.getZ() * along)), yaw + " " + along);
            }
            assertFalse(box.contains(her.add(way.getX() * 7, 2, way.getZ() * 7)), "in front of her at " + yaw);
            assertEquals(box, box.minmax(legs));
        }
    }

    @Test
    void onlyWhoeverStandsBehindARockIsSafe() {
        double half = Boulders.Size.MEDIUM.radius();
        Vector rock = BroodMoves.way(45).multiply(12.5);
        assertTrue(BroodMoves.hides(rock, half, BroodMoves.way(45).multiply(16)));
        assertFalse(BroodMoves.hides(rock, half, BroodMoves.way(45).multiply(9)));
        assertFalse(BroodMoves.hides(rock, half, BroodMoves.way(225).multiply(16)));
        assertFalse(BroodMoves.hides(rock, half, BroodMoves.way(65).multiply(16)));
        // The shadow gets wider, like that of anything, and a small rock has a small one.
        Vector aside = BroodMoves.way(135).multiply(3);
        assertFalse(BroodMoves.hides(rock, half, BroodMoves.way(45).multiply(13).add(aside)));
        assertTrue(BroodMoves.hides(rock, half, BroodMoves.way(45).multiply(19).add(aside)));
        assertFalse(BroodMoves.hides(rock, Boulders.Size.SMALL.radius(), BroodMoves.way(45).multiply(19).add(aside)));
    }

    /** Many nests with rocks, wherever she lies when they fall. */
    private void everyNest(BiConsumer<Location, List<BroodMoves.Rock>> check) {
        Random random = new Random(7);
        for (int i = 0; i < 2000; i++) {
            Location her = BroodMoves.at(middle, random.nextDouble(360), random.nextDouble(14.5));
            check.accept(her, BroodMoves.rocks(middle, her, random));
        }
    }

    @Test
    void rocksOfAllSizesFallSomewhereElseEveryTime() {
        Set<Location> places = new HashSet<>();
        everyNest((her, rocks) -> {
            assertEquals(5, rocks.size());
            assertEquals(EnumSet.allOf(Boulders.Size.class), EnumSet.copyOf(rocks.stream().map(BroodMoves.Rock::size).toList()));
            rocks.forEach(rock -> places.add(rock.place()));
        });
        assertTrue(places.size() > 200, "only " + places.size());
    }

    @Test
    void rocksAreInTheWayOfNothing() {
        everyNest((her, rocks) -> {
            for (BroodMoves.Rock rock : rocks) {
                assertTrue(away(rock.place(), her) >= rock.size().radius() + 5);
                for (int clutch : BroodMoves.CLUTCHES) {
                    for (Location egg : BroodMoves.eggs(BroodMoves.at(middle, clutch, BroodMoves.CLUTCH_RADIUS))) assertTrue(away(egg, rock.place()) > rock.size().impact() + 0.5);
                }
                for (BroodMoves.Rock other : rocks) assertTrue(rock == other || away(rock.place(), other.place()) >= rock.size().radius() + other.size().radius() + 4);
            }
        });
    }

    /** Wherever she spins, every rock hides somebody who still stands within the nest. */
    @Test
    void everyRockHelpsAgainstAllSpikes() {
        Random random = new Random(3);
        everyNest((her, rocks) -> {
            Location aside = BroodMoves.aside(middle, rocks.stream().map(BroodMoves.Rock::place).toList(), random);
            for (Location from : List.of(middle, aside)) {
                for (BroodMoves.Rock rock : rocks) {
                    assertTrue(away(rock.place(), from) > rock.size().radius() + 2.5, "she spins in a rock");
                    Vector way = rock.place().toVector().subtract(from.toVector());
                    Vector place = way.clone().add(way.clone().normalize().multiply(rock.size().radius() + 1));
                    assertTrue(BroodMoves.hides(way, rock.size().radius(), place));
                    assertTrue(place.add(from.toVector()).length() < BroodMoves.NEST - 0.5);
                }
            }
        });
    }

    @Test
    void eggsLieApartAndAwayFromTheWallsSheClimbs() {
        for (int clutch : BroodMoves.CLUTCHES) {
            List<Location> eggs = BroodMoves.eggs(BroodMoves.at(middle, clutch, BroodMoves.CLUTCH_RADIUS));
            for (Location egg : eggs) {
                for (Location other : eggs) assertTrue(egg == other || away(egg, other) > 2);
                for (int wall : BroodMoves.WALLS) assertTrue(away(egg, BroodMoves.at(middle, wall, BroodMoves.NEST - 5.5)) > 6, clutch + " " + wall);
                assertTrue(egg.toVector().length() < BroodMoves.NEST - 1);
            }
        }
    }

    @Test
    void sheJumpsMoreOftenAndLaysMoreEggsTowardsTheEnd() {
        assertEquals(List.of(2, 2, 3, 3, 4), IntStream.rangeClosed(1, 5).map(BroodMoves::jumps).boxed().toList());
        assertEquals(List.of(1, 1, 1, 2, 2, 2), IntStream.rangeClosed(0, 5).map(BroodMoves::clutch).boxed().toList());
    }

    @Test
    void nobodyCanCountUntilSheJumps() {
        Random random = new Random(5);
        List<Integer> times = IntStream.range(0, 2000).map(i -> BroodMoves.nextJump(400, random)).boxed().toList();
        assertTrue(times.stream().allMatch(time -> time >= 240 && time <= 560));
        assertTrue(times.stream().distinct().count() > 200);
        assertEquals(400, times.stream().mapToInt(Integer::intValue).average().orElseThrow(), 10);
    }

    @Test
    void anEggGlowsAndThenKnocksForFourSeconds() {
        assertEquals(1, BroodMoves.ripeness(0, 280));
        assertEquals(1, BroodMoves.ripeness(97, 280));
        assertEquals(2, BroodMoves.ripeness(98, 280));
        assertEquals(2, BroodMoves.ripeness(199, 280));
        assertEquals(3, BroodMoves.ripeness(200, 280));
    }

    /** The numbers of the concept, in blocks. */
    @Test
    void herBlowsReachAsFarAsTheyLook() {
        Strike bite = BroodMoves.BROODING.move("bite").strikes().getFirst();
        assertTrue(bite.hits(5 / SIZE, 0));
        assertTrue(bite.hits(3 / SIZE, 3 / SIZE));
        assertFalse(bite.hits(-2 / SIZE, 0));
        assertFalse(bite.hits(8 / SIZE, 0));
        Strike sting = BroodMoves.BROODING.move("sting").strikes().getFirst();
        assertTrue(sting.hits(9.8 / SIZE, 0));
        assertFalse(sting.hits(6 / SIZE, 1.9 / SIZE));
        Strike stomp = BroodMoves.BROODING.move("stomp").strikes().getFirst();
        assertTrue(stomp.hits(-4 / SIZE, 2 / SIZE));
        assertFalse(stomp.hits(-6.5 / SIZE, 0));
    }

    @Test
    void sheFightsTheSameWithoutHerBrood() {
        assertEquals(BroodMoves.BROODING.moves().stream().map(BossMove::animation).toList(), BroodMoves.SPENT.moves().stream().map(BossMove::animation).toList());
        for (String open : List.of("splash", "dizzy")) assertTrue(BroodMoves.SPENT.move(open).strikes().isEmpty());
    }
}
