package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.boss.StrixGamesPlan.Cell;
import de.erethon.aether.creature.boss.StrixGamesPlan.Door;
import de.erethon.aether.creature.boss.StrixGamesPlan.Spot;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class StrixGamesPlanTest {

    private static final List<StrixGamesPlan> PLANS = IntStream.rangeClosed(1, 4).mapToObj(StrixGamesPlan::of).toList();
    private static final List<StrixGamesPlan> DIVIDED = PLANS.subList(1, 4);
    /** The sand reaches that far, see the chamber. */
    private static final double SAND = 22.6;
    private static final double EYES = 1.62;

    private record Column(int x, int z) {
    }


    private static Set<Column> columns(List<Cell> cells, int up) {
        Set<Column> columns = new HashSet<>();
        for (Cell cell : cells) if (cell.up() == up) columns.add(new Column(cell.x(), cell.z()));
        return columns;
    }

    /** Everything that can be reached from a place, also between two blocks that only touch at an edge. */
    private static Set<Column> reach(Spot from, Set<Column> closed) {
        Deque<Column> next = new ArrayDeque<>(List.of(new Column((int) Math.round(from.x()), (int) Math.round(from.z()))));
        Set<Column> reached = new HashSet<>(next);
        while (!next.isEmpty()) {
            Column at = next.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Column to = new Column(at.x + dx, at.z + dz);
                    if (Math.hypot(to.x, to.z) <= SAND && !closed.contains(to) && reached.add(to)) next.add(to);
                }
            }
        }
        return reached;
    }

    @Test
    void everyPlayerGetsASectorOfTheSameSize() {
        for (int players = 1; players <= 4; players++) {
            StrixGamesPlan plan = StrixGamesPlan.of(players);
            assertEquals(players, plan.sectors());
            for (int sector = 0; sector < players; sector++) assertEquals(360.0 / players, plan.width(sector), 1e-9);
        }
        assertEquals(4, StrixGamesPlan.of(7).sectors());
        assertEquals(1, StrixGamesPlan.of(0).sectors());
    }

    @Test
    void zonesHaveNoGapsAndMeetInTheMiddleOfTheWalls() {
        for (StrixGamesPlan plan : DIVIDED) {
            for (int wall = 0; wall < plan.sectors(); wall++) {
                for (double radius = 0.5; radius < 26; radius += 0.5) {
                    Spot after = Spot.at(plan.walls().get(wall) + 0.01, radius), before = Spot.at(plan.walls().get(wall) - 0.01, radius);
                    assertEquals(wall, plan.sectorAt(after.x(), after.z()));
                    assertEquals((wall + plan.sectors() - 1) % plan.sectors(), plan.sectorAt(before.x(), before.z()));
                }
            }
        }
    }

    /** Other groups are in the same world. */
    @Test
    void zonesEndBehindTheArena() {
        for (StrixGamesPlan plan : DIVIDED) {
            for (int angle = 0; angle < 360; angle += 5) {
                Spot edge = Spot.at(angle, 26), away = Spot.at(angle, 32);
                assertEquals(1, IntStream.range(0, plan.sectors()).filter(sector -> plan.isZone(sector, edge.x(), 0, edge.z())).count());
                assertEquals(0, IntStream.range(0, plan.sectors()).filter(sector -> plan.isZone(sector, away.x(), 0, away.z())).count());
                assertFalse(plan.isArena(edge.x(), -StrixHalls.APART, edge.z()));
            }
        }
    }

    @Test
    void nobodyGetsFromOneSectorIntoAnother() {
        for (StrixGamesPlan plan : DIVIDED) {
            List<Cell> all = new ArrayList<>(plan.stone());
            all.addAll(plan.sheet());
            for (int up = 0; up < StrixGamesPlan.CLOSED; up++) {
                Set<Column> closed = columns(all, up);
                for (int sector = 0; sector < plan.sectors(); sector++) {
                    for (Column column : reach(plan.start(sector), closed)) {
                        // Above the plinth there is room that nobody gets into.
                        assertEquals(sector, plan.sectorAt(column.x, column.z), plan.sectors() + " sectors, height " + up + ", " + column);
                    }
                }
            }
        }
    }

    @Test
    void allWallsAreSixHighAndClosed() {
        for (StrixGamesPlan plan : DIVIDED) {
            for (int wall = 0; wall < plan.sectors(); wall++) {
                for (int up = 0; up < StrixGamesPlan.HEIGHT; up++) {
                    Set<Column> stone = columns(plan.stone(), up);
                    for (double along = StrixGamesPlan.PLINTH + 0.8; along < 23; along += 0.25) {
                        Spot spot = Spot.at(plan.walls().get(wall), along);
                        assertTrue(stone.contains(new Column((int) Math.round(spot.x()), (int) Math.round(spot.z()))));
                    }
                }
            }
        }
        assertTrue(StrixGamesPlan.of(1).stone().isEmpty());
        assertTrue(StrixGamesPlan.of(1).sheet().isEmpty());
    }

    /** The same numbers as in tools/chambers/raids/strix.py of Ariadne. */
    @Test
    void wallsMissTheNichesAndThePerch() {
        for (StrixGamesPlan plan : DIVIDED) {
            for (Cell cell : plan.stone()) {
                for (int niche : StrixHalls.NICHES) {
                    Spot way = Spot.at(niche, 1);
                    double deep = cell.x() * way.x() + cell.z() * way.z(), aside = Math.abs(cell.x() * way.z() - cell.z() * way.x());
                    assertFalse(deep > 20 && aside < 2.9, plan.sectors() + " sectors, niche " + niche + ", " + cell);
                }
                assertFalse(cell.z() <= -17 && Math.abs(cell.x()) <= 5, plan.sectors() + " sectors, perch, " + cell);
            }
        }
    }

    @Test
    void everybodyBeginsWithRoomAroundThem() {
        for (StrixGamesPlan plan : PLANS) {
            for (int sector = 0; sector < plan.sectors(); sector++) {
                Spot start = plan.start(sector), rises = plan.rises(sector), guards = plan.guards(sector);
                for (int angle = 0; angle < 360; angle += 15) {
                    Spot edge = Spot.at(angle, 2.5);
                    Column at = new Column((int) Math.round(start.x() + edge.x()), (int) Math.round(start.z() + edge.z()));
                    assertFalse(plan.isBuilt(at.x, at.z), "circle in a wall");
                    assertEquals(sector, plan.sectorAt(start.x() + edge.x(), start.z() + edge.z()));
                }
                assertTrue(plan.isClear(sector, rises.x(), rises.z()));
                assertTrue(plan.isClear(sector, guards.x(), guards.z()));
                assertTrue(Math.hypot(start.x() - rises.x(), start.z() - rises.z()) >= 5.99);
                // He must not rise below her box.
                assertFalse(rises.z() < -15.5 && Math.abs(rises.x()) < 7);
            }
        }
    }

    @Test
    void whoeverIsMovedStandsInTheirSector() {
        Random random = new Random(5);
        for (StrixGamesPlan plan : DIVIDED) {
            for (int i = 0; i < 20000; i++) {
                Spot from = Spot.at(random.nextDouble(360), random.nextDouble(26));
                int sector = random.nextInt(plan.sectors());
                Spot to = plan.free(sector, from.x(), from.z());
                assertTrue(plan.isClear(sector, to.x(), to.z()), from + " to " + to);
                for (double dx : new double[]{-0.3, 0.3}) {
                    for (double dz : new double[]{-0.3, 0.3}) assertFalse(plan.isBuilt((int) Math.round(to.x() + dx), (int) Math.round(to.z() + dz)), "in a wall at " + to);
                }
                if (plan.isClear(sector, from.x(), from.z())) assertEquals(from, to);
            }
        }
    }

    @Test
    void doorsLeadFromOneSectorIntoTheOtherAndNowhereElse() {
        for (StrixGamesPlan plan : DIVIDED) {
            for (int from = 0; from < plan.sectors(); from++) {
                for (int to = 0; to < plan.sectors(); to++) {
                    if (from == to) continue;
                    Spot start = plan.start(from);
                    Door door = plan.door(from, to, start.x(), start.z());
                    String name = plan.sectors() + " sectors, " + from + " to " + to;
                    for (int up = 0; up < 2; up++) {
                        Set<Column> closed = columns(plan.stone(), up), open = columns(door.cells(), up);
                        assertTrue(closed.containsAll(open), name);
                        closed.removeAll(open);
                        Set<Column> reached = reach(start, closed);
                        Spot goal = plan.start(to);
                        assertTrue(reached.contains(new Column((int) Math.round(goal.x()), (int) Math.round(goal.z()))), name);
                        reached.removeAll(open);
                        for (Column column : reached) assertTrue(List.of(from, to).contains(plan.sectorAt(column.x, column.z)), name + " also leads to " + column);
                    }
                    assertTrue(door.cells().stream().allMatch(cell -> Math.hypot(cell.x(), cell.z()) < 9.5), "not beside the plinth");
                    assertTrue(plan.isClear(from, door.step().x(), door.step().z()), name + ": nobody can stand in front of it");
                    assertFalse(door.has(door.step().x(), door.step().z()));
                }
            }
        }
    }

    @Test
    void withTwoSectorsTheCloserDoorOpens() {
        StrixGamesPlan plan = StrixGamesPlan.of(2);
        Spot north = Spot.at(40, 9), south = Spot.at(180, 9);
        assertTrue(plan.door(0, 1, north.x(), north.z()).step().z() < 0);
        assertTrue(plan.door(0, 1, south.x(), south.z()).step().z() > 0);
    }

    @Test
    void everybodyGetsTheirOwnSectorCloseToThem() {
        Random random = new Random(8);
        for (StrixGamesPlan plan : PLANS) {
            for (int i = 0; i < 300; i++) {
                List<Spot> players = IntStream.range(0, plan.sectors()).mapToObj(player -> Spot.at(random.nextDouble(360), random.nextDouble(20))).toList();
                int[] places = plan.places(players);
                assertEquals(plan.sectors(), Arrays.stream(places).distinct().count());
            }
            List<Spot> there = IntStream.range(0, plan.sectors()).mapToObj(plan::start).toList();
            assertArrayEquals(IntStream.range(0, plan.sectors()).toArray(), plan.places(there));
        }
        assertEquals(0, StrixGamesPlan.of(4).places(List.of()).length);
    }

    /** Only the part above the heads of players turns to glass when she gazes. */
    @Test
    void herGazeReachesEverySector() {
        for (StrixGamesPlan plan : DIVIDED) {
            for (int sector = 0; sector < plan.sectors(); sector++) {
                int seen = 0, all = 0;
                for (int x = -20; x <= 20; x++) {
                    for (int z = -20; z <= 20; z++) {
                        if (Math.hypot(x, z) > 20.5 || !plan.isClear(sector, x, z)) continue;
                        all++;
                        if (isSeen(plan, x, z, 3)) seen++;
                    }
                }
                assertTrue(seen >= 0.7 * all, plan.sectors() + " sectors, " + sector + ": only " + 100 * seen / all + " %");
            }
        }
    }

    private static boolean isSeen(StrixGamesPlan plan, double x, double z, double wall) {
        double eyesX = 0, eyesY = 10.8, eyesZ = -17.8;
        for (int i = 1; i < 200; i++) {
            double t = i / 200.0, height = EYES + (eyesY - EYES) * t;
            if (height < wall && plan.isBuilt((int) Math.round(x + (eyesX - x) * t), (int) Math.round(z + (eyesZ - z) * t))) return false;
        }
        return true;
    }

    /** In the dungeon she has 1.6 times as much against four as against one. */
    @Test
    void aGladiatorCanTakeEquallyMuchInEveryGroup() {
        for (int group = 1; group <= 4; group++) assertEquals(1600, StrixGamesPlan.fullHealth(1000 * (1 + 0.2 * (group - 1)), 0.2, group), 1e-6);
        assertEquals(1000, StrixGamesPlan.fullHealth(1000, 0, 1), 1e-9);
        assertEquals(1600, StrixGamesPlan.fullHealth(1600, 0.2, 7), 1e-6);
    }

    /** They come back in front of the door, where a wall stands between three sectors. */
    @Test
    void whoeverComesBackIntoAWallIsBroughtOutOfIt() {
        StrixGamesPlan plan = StrixGamesPlan.of(3);
        assertTrue(plan.isInside(0, 16));
        int home = plan.sectorAt(0, 16);
        StrixGamesPlan.Spot out = plan.free(home, 0, 16);
        assertFalse(plan.isInside(out.x(), out.z()));
        assertEquals(home, plan.sectorAt(out.x(), out.z()));
        for (int sector = 0; sector < plan.sectors(); sector++) assertFalse(plan.isInside(plan.start(sector).x(), plan.start(sector).z()));
        assertFalse(StrixGamesPlan.of(1).isInside(0, 16));
    }
}
