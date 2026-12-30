package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AlgatusBossTest {

    private static final double SIZE = 1.35;
    private final Location middle = new Location(null, 0, 0, 0);

    private static double away(Location a, Location b) {
        return a.toVector().distance(b.toVector());
    }

    /** The numbers of the concept, which are for the model at its normal size. */
    @Test
    void theScreamReachesAsFarAsItLooks() {
        Strike scream = AlgatusMoves.SKARUL.move("scream").strikes().getFirst();
        assertEquals(24, scream.tick());
        assertTrue(scream.hits(7.5 / SIZE, 0));
        assertTrue(scream.hits(1 / SIZE, 5 / SIZE));
        assertFalse(scream.hits(9 / SIZE, 0));
        assertFalse(scream.hits(-3 / SIZE, 0));
    }

    @Test
    void theMovesLastAsLongAsTheirAnimations() {
        Map<String, Integer> ticks = Map.of("raise", 96, "chains", 56, "bolts", 84, "discharge", 206);
        ticks.forEach((move, length) -> assertEquals(length, AlgatusMoves.ALGATUS.move(move).ticks(), move));
        Map<String, Integer> other = Map.of("scream", 56, "floor", 170, "rain", 96, "bond", 24);
        other.forEach((move, length) -> assertEquals(length, AlgatusMoves.SKARUL.move(move).ticks(), move));
    }

    @Test
    void everythingIsShotBeforeTheAnimationEnds() {
        assertEquals(6, AlgatusMoves.SHOTS.stream().distinct().count());
        assertTrue(AlgatusMoves.SHOTS.getLast() < AlgatusMoves.ALGATUS.move("bolts").ticks());
        assertEquals(20, AlgatusMoves.RAIN_COUNT);
        int lastUp = AlgatusMoves.RAIN_FROM + (AlgatusMoves.RAIN_COUNT - 1) * AlgatusMoves.RAIN_GAP;
        assertTrue(lastUp < AlgatusMoves.RAIN_FALLS);
    }

    /** Whoever stands on a slab has no room to dodge. */
    @Test
    void theRainIsOverBeforeTheFloorBurns() {
        int warning = 26;
        int lastHit = AlgatusMoves.RAIN_FALLS + (AlgatusMoves.RAIN_COUNT - 1) * AlgatusMoves.RAIN_FALL_GAP + warning;
        assertTrue(lastHit < AlgatusMoves.SKARUL.move("rain").ticks() + AlgatusMoves.SKARUL.pause() + AlgatusMoves.FLOOR_BURNS);
    }

    @Test
    void theTombsLieApartAndWithinTheRoom() {
        List<Location> tombs = AlgatusMoves.TOMBS.stream().map(angle -> AlgatusMoves.at(middle, angle, AlgatusMoves.TOMB_RADIUS)).toList();
        assertEquals(6, tombs.size());
        for (Location one : tombs) {
            // Half the diagonal of a slab of 4 by 3 blocks is 2.5.
            assertTrue(one.toVector().length() + 2.5 < AlgatusMoves.ARENA);
            for (Location other : tombs) assertTrue(one == other || away(one, other) > 5.5);
        }
    }

    @Test
    void noKnightRisesOnATomb() {
        for (Location grave : AlgatusMoves.ring(middle, 8, AlgatusMoves.KNIGHT_RING)) {
            assertEquals(14, grave.toVector().length(), 1e-6);
            for (int angle : AlgatusMoves.TOMBS) assertTrue(away(grave, AlgatusMoves.at(middle, angle, AlgatusMoves.TOMB_RADIUS)) > 2.5);
        }
    }

    @Test
    void onlyWhoeverStandsHigherThanTheFloorIsSafeFromIt() {
        assertTrue(AlgatusMoves.burns(0));
        assertTrue(AlgatusMoves.burns(0.5));
        assertTrue(AlgatusMoves.burns(-1));
        assertFalse(AlgatusMoves.burns(1));
        assertFalse(AlgatusMoves.burns(2.2));
    }

    @Test
    void theBondNeverTakesMoreThanItsLimitInASecond() {
        SoulBond.Debt debt = new SoulBond.Debt();
        debt.add(2);
        assertEquals(2, debt.pay(3));
        debt.add(10);
        assertEquals(1, debt.pay(3));
        // What was above the limit is gone.
        assertEquals(0, debt.pay(3));
        debt.add(10);
        assertEquals(3, debt.pay(3));
        debt.add(10);
        assertEquals(0, debt.pay(3));
        debt.add(10);
        assertEquals(3, debt.pay(3));
    }

    @Test
    void allOthersOnAChainShareWhatHurtsOne() {
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), third = UUID.randomUUID(), free = UUID.randomUUID();
        List<UUID> chained = List.of(first, second, third);
        Map<UUID, Double> owed = new HashMap<>();
        Chains.spread(owed, chained, first, 8, 0.5);
        assertEquals(Map.of(second, 4.0, third, 4.0), owed);
        Chains.spread(owed, chained, second, 2, 0.5);
        assertEquals(Map.of(first, 1.0, second, 4.0, third, 5.0), owed);
        Chains.spread(owed, chained, free, 8, 0.5);
        assertEquals(5, owed.get(third));
    }

    @Test
    void theChainsLeaveEverybodyAlive() {
        assertEquals(4, Chains.within(4, 20));
        assertEquals(2, Chains.within(4, 3));
        assertEquals(0, Chains.within(4, 1));
        assertEquals(0, Chains.within(4, 0.5));
    }
}
