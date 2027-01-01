package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleBinaryOperator;

import static org.junit.jupiter.api.Assertions.*;

class CoverTest {

    private static final double LEASH = 22;

    private static double rank(double toTarget, double toBoss, double toHome, Cover.Screen screen) {
        return Cover.rank(toTarget, toBoss, toHome, LEASH, screen);
    }

    private static void assertForbidden(double rank) {
        assertEquals(Double.NEGATIVE_INFINITY, rank);
    }

    @Test
    void theTargetIsNeitherTooCloseNorTooFar() {
        assertForbidden(rank(7.9, 10, 5, Cover.Screen.TRUNK));
        assertForbidden(rank(18.1, 10, 5, Cover.Screen.TRUNK));
        assertTrue(Double.isFinite(rank(8, 10, 5, Cover.Screen.NONE)));
        assertTrue(Double.isFinite(rank(18, 10, 5, Cover.Screen.NONE)));
    }

    @Test
    void heStaysInHisArenaAndReallyMoves() {
        assertForbidden(rank(12, 10, LEASH + 0.1, Cover.Screen.TRUNK));
        assertTrue(Double.isFinite(rank(12, 10, LEASH, Cover.Screen.TRUNK)));
        assertForbidden(rank(12, Cover.MOVES - 0.1, 5, Cover.Screen.TRUNK));
    }

    @Test
    void aTrunkIsBetterThanAWallAndAWallBetterThanNothing() {
        double trunk = rank(12, 10, 5, Cover.Screen.TRUNK), wall = rank(12, 10, 5, Cover.Screen.WALL), nothing = rank(12, 10, 5, Cover.Screen.NONE);
        assertTrue(trunk > wall && wall > nothing);
        assertTrue(rank(12, 20, 5, Cover.Screen.TRUNK) > rank(12, 9, 5, Cover.Screen.WALL));
    }

    @Test
    void theNearestTrunkWins() {
        assertTrue(rank(16, 6, 5, Cover.Screen.TRUNK) > rank(9, 14, 5, Cover.Screen.TRUNK));
    }

    private static final Cover.Body BODY = new Cover.Body(2.2, 7.1, 1.1);
    private static final Cover.Dash AMBUSH = LeshyMoves.ambush(1);

    /** Ground made of columns of blocks, with trunks on it that are too high to step on. */
    private static final class Forest implements Cover.Land {
        private final DoubleBinaryOperator height;
        private final List<double[]> trunks = new ArrayList<>();

        private Forest(DoubleBinaryOperator height) {
            this.height = height;
        }

        /** Of one block, with its corner there. */
        private Forest trunk(double x, double z) {
            return trunk(x, z, 1, 1);
        }

        private Forest trunk(double x, double z, double wide, double deep) {
            trunks.add(new double[]{x, z, x + wide, z + deep});
            return this;
        }

        private double highest(Location place, double width) {
            double most = Double.NEGATIVE_INFINITY;
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
                most = Math.max(most, height.applyAsDouble(place.getX() + x * width / 10, place.getZ() + z * width / 10));
            }
            return most;
        }

        @Override
        public Location ground(Location place, double level, double climb, double width) {
            double y = highest(place, width);
            return Math.abs(y - level) > climb ? null : new Location(null, place.getX(), y, place.getZ());
        }

        @Override
        public boolean hasRoom(Location ground, double width, double tall) {
            double half = width / 2, x = ground.getX(), z = ground.getZ();
            return highest(ground, width) <= ground.getY() + 0.05
                    && trunks.stream().noneMatch(trunk -> x + half > trunk[0] && x - half < trunk[2] && z + half > trunk[1] && z - half < trunk[3]);
        }

        @Override
        public Cover.Screen screen(Location target, Location place) {
            return Cover.Screen.NONE;
        }
    }

    private static Location at(double x, double y, double z) {
        return new Location(null, x, y, z);
    }

    private static boolean isFree(Forest forest) {
        return Cover.isLaneFree(forest, at(0, 0, 0), at(10, 0, 0), BODY, AMBUSH);
    }

    @Test
    void aTrunkInTheWayStopsTheDash() {
        assertTrue(isFree(new Forest((x, z) -> 0)));
        assertFalse(isFree(new Forest((x, z) -> 0).trunk(3, -0.5)));
        // It only touches his shoulder, but he is as wide as that.
        assertFalse(isFree(new Forest((x, z) -> 0).trunk(3, 0.9)));
        assertTrue(isFree(new Forest((x, z) -> 0).trunk(3, 1.2)));
    }

    @Test
    void whatTheBlowReachesOverIsNotInTheWay() {
        assertTrue(isFree(new Forest((x, z) -> 0).trunk(8, -0.5)));
        assertTrue(Cover.isLaneFree(new Forest((x, z) -> 0).trunk(2, -0.5), at(0, 0, 0), at(4, 0, 0), BODY, AMBUSH));
    }

    @Test
    void heStepsUpOneBlockButNotTwo() {
        assertTrue(isFree(new Forest((x, z) -> x < 2 ? 0 : x < 5 ? 1 : 2)));
        assertFalse(isFree(new Forest((x, z) -> x < 3 ? 0 : 2)));
        assertTrue(isFree(new Forest((x, z) -> x < 3 ? 0 : -3)));
        // The way down does not help him over the next step.
        assertFalse(isFree(new Forest((x, z) -> x < -0.5 ? 0 : x < 5 ? -1 : 1)));
    }

    private static Location dashStart(Forest forest) {
        return Cover.dashStart(forest, at(0, 0, 0), at(-8, 0, 0), at(10, 0, 0), at(5, 0, 0), LEASH, BODY, AMBUSH);
    }

    @Test
    void heStaysInHisCoverIfNothingIsInTheWay() {
        assertEquals(at(0, 0, 0), dashStart(new Forest((x, z) -> 0)));
    }

    @Test
    void heComesOutRightBesideTheTrunk() {
        Forest forest = new Forest((x, z) -> 0).trunk(2, -0.5);
        Location start = dashStart(forest);
        assertNotNull(start);
        assertTrue(Math.abs(start.getZ()) > 1.6 && Math.abs(start.getZ()) < 3.3);
        assertTrue(Cover.isLaneFree(forest, start, at(10, 0, 0), BODY, AMBUSH));
        double away = Math.hypot(10 - start.getX(), start.getZ());
        assertTrue(away >= Cover.NEAREST && away <= AMBUSH.farthest());
        assertEquals(-90, Location.normalizeYaw(start.getYaw()), 20);
    }

    @Test
    void heTakesTheSideThatIsFree() {
        for (int i = 0; i < 20; i++) {
            Location start = dashStart(new Forest((x, z) -> 0).trunk(2, -0.5, 1, 12));
            assertNotNull(start);
            assertTrue(start.getZ() < 0);
        }
    }

    @Test
    void aWallLeavesHimNoWayToDash() {
        assertNull(dashStart(new Forest((x, z) -> 0).trunk(2, -12, 1, 24)));
    }

    /** Otherwise one player on a rock would keep him from vanishing. */
    @Test
    void whoeverStandsHighUpDoesNotKeepHimFromVanishing() {
        Forest rock = new Forest((x, z) -> Math.abs(x) < 2 && Math.abs(z) < 2 ? 9 : 0);
        Location place = Cover.find(rock, at(12, 0, 0), at(0, 9, 0), at(0, 0, 0), LEASH, BODY, AMBUSH);
        assertNotNull(place);
        assertEquals(0, place.getY(), 1e-9);
    }

    @Test
    void heStaysAtTheHeightOfTheTargetIfHeCan() {
        Forest hill = new Forest((x, z) -> x > -3 ? 5 : 0);
        Location place = Cover.find(hill, at(-12, 0, 0), at(5, 5, 0), at(0, 0, 0), LEASH, BODY, AMBUSH);
        assertNotNull(place);
        assertEquals(5, place.getY(), 1e-9);
    }

    @Test
    void aBlowThatWouldOnlyJustTouchDoesNotBegin() {
        Forest meadow = new Forest((x, z) -> 0);
        assertTrue(Cover.isLaneFree(meadow, at(0, 0, 0), at(AMBUSH.farthest(), 0, 0), BODY, AMBUSH));
        assertFalse(Cover.isLaneFree(meadow, at(0, 0, 0), at(AMBUSH.farthest() + 0.1, 0, 0), BODY, AMBUSH));
    }

    /** Without that he would take the nearest place, which is behind the wall. */
    @Test
    void heLooksForAPlaceFromWhichHeCanDash() {
        Forest forest = new Forest((x, z) -> 0).trunk(-4, -5, 1, 10);
        for (int i = 0; i < 20; i++) {
            Location place = Cover.find(forest, at(-14, 0, 0), at(0, 0, 0), at(0, 0, 0), LEASH, BODY, AMBUSH);
            assertNotNull(place);
            assertNotNull(Cover.dashStart(forest, place, at(-14, 0, 0), at(0, 0, 0), at(0, 0, 0), LEASH, BODY, AMBUSH));
        }
    }
}
