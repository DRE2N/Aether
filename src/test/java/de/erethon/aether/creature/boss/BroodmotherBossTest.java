package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BroodmotherBossTest {

    private static final double SIZE = 1.4;
    private final Location middle = new Location(null, 0, 0, 0);

    private static double away(Location a, Location b) {
        return a.toVector().distance(b.toVector());
    }

    @Test
    void onlyWhoeverStandsBehindARockIsSafe() {
        Vector rock = BroodMoves.way(45).multiply(BroodMoves.ROCK_RADIUS);
        assertTrue(BroodMoves.hides(rock, BroodMoves.way(45).multiply(16)));
        assertFalse(BroodMoves.hides(rock, BroodMoves.way(45).multiply(9)));
        assertFalse(BroodMoves.hides(rock, BroodMoves.way(225).multiply(16)));
        assertFalse(BroodMoves.hides(rock, BroodMoves.way(65).multiply(16)));
        // The shadow gets wider, like that of anything.
        Vector aside = BroodMoves.way(135);
        assertFalse(BroodMoves.hides(rock, BroodMoves.way(45).multiply(13).add(aside.clone().multiply(2.8))));
        assertTrue(BroodMoves.hides(rock, BroodMoves.way(45).multiply(19).add(aside.clone().multiply(2.8))));
    }

    /** Wherever she jumps for the second time, every rock still hides somebody within the nest. */
    @Test
    void everyRockHelpsAgainstTheSecondSpikes() {
        for (int side = 0; side < 360; side += 90) {
            Vector from = BroodMoves.way(side).multiply(6);
            for (int angle : BroodMoves.ROCKS) {
                Vector rock = BroodMoves.way(angle).multiply(BroodMoves.ROCK_RADIUS).subtract(from);
                Vector place = rock.clone().add(rock.clone().normalize().multiply(3.5));
                assertTrue(BroodMoves.hides(rock, place));
                assertTrue(place.add(from).length() < BroodMoves.NEST - 0.5, side + " " + angle);
            }
        }
    }

    @Test
    void nothingInTheNestIsInTheWayOfAnythingElse() {
        for (int clutch : BroodMoves.CLUTCHES) {
            Location nest = BroodMoves.at(middle, clutch, BroodMoves.CLUTCH_RADIUS);
            for (Location egg : BroodMoves.eggs(nest, 4)) {
                for (int rock : BroodMoves.ROCKS) assertTrue(away(egg, BroodMoves.at(middle, rock, BroodMoves.ROCK_RADIUS)) > Boulders.IMPACT + 0.5, clutch + " " + rock);
                for (int wall : BroodMoves.WALLS) assertTrue(away(egg, BroodMoves.at(middle, wall, BroodMoves.NEST - 5.5)) > 6, clutch + " " + wall);
                assertTrue(egg.toVector().length() < BroodMoves.NEST - 1);
            }
        }
    }

    @Test
    void eggsOfAClutchLieApart() {
        for (int phase = 0; phase <= 5; phase++) {
            List<Location> eggs = BroodMoves.eggs(middle, BroodMoves.clutch(phase));
            for (Location one : eggs) for (Location other : eggs) assertTrue(one == other || away(one, other) > 2, "part " + phase);
        }
        assertEquals(List.of(2, 2, 3, 3, 3, 4), java.util.stream.IntStream.rangeClosed(0, 5).map(BroodMoves::clutch).boxed().toList());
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
