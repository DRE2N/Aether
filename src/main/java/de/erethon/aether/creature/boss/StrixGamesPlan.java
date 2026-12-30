package de.erethon.aether.creature.boss;

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * How the arena of Strix is divided for the duels: a round plinth in the middle, and walls from it to the wall of the
 * arena. Everything is measured from the middle of the floor in blocks, x to the east and z to the south, and angles go
 * clockwise from the north. Sector i lies between wall i and the next one. A single player has the whole arena.
 */
final class StrixGamesPlan {

    /** More duels than that do not fit in. */
    static final int MOST = 4;

    static final double PLINTH = 5.2;
    static final int PLINTH_HEIGHT = 3;
    /** Of a wall. Whoever stands on the ground cannot see over it. */
    static final int HEIGHT = 6;
    /** Up to there nobody gets over it, with whatever they can do. */
    static final int CLOSED = 10;
    static final double HALF_WALL = 1.5;
    /** The gratings only need a thin sheet, but one without a gap between two blocks that touch at an edge. */
    private static final double HALF_SHEET = 0.75;
    /** Walls go on until they meet the wall of the arena. */
    private static final double OUTER = 24;
    /** Everything of the arena is within that, and the next dungeon is farther away. */
    private static final double ARENA = 28;
    private static final double SKY = 20;

    /** Whoever is that far from the line of a wall touches none of its blocks. */
    private static final double CLEAR = 2.75;
    private static final double INNER_CLEAR = PLINTH + 1.2;
    /** Behind that things stand at the wall. */
    private static final double OUTER_CLEAR = 20.5;

    private static final double DOOR_FROM = 5.7;
    private static final double DOOR_TO = 8.8;
    private static final int DOOR_HEIGHT = 3;
    /** The way through the plinth has a roof. */
    private static final int TUNNEL_HEIGHT = 2;
    private static final double DOORSTEP = HALF_WALL + 1.9;

    private static final double START = 9;
    private static final double RISES = 15;
    private static final double GUARDS = 13;
    /** One grating is as wide as three blocks. */
    private static final double GRATE = 3;

    /** They miss the niches and the perch, so nobody has less room than the others. */
    private static final double[][] WALLS = {{}, {22.5, 202.5}, {60, 180, 300}, {22.5, 112.5, 202.5, 292.5}};
    /** How far a gladiator can be led away from the middle of his sector. */
    private static final double[] LEASHES = {15, 10, 8, 7};

    /** A place on the floor. */
    record Spot(double x, double z) {

        static @NotNull Spot at(double angle, double radius) {
            return new Spot(Math.sin(Math.toRadians(angle)) * radius, -Math.cos(Math.toRadians(angle)) * radius);
        }

        double away() {
            return Math.hypot(x, z);
        }
    }

    /** A block, seen from the one in the middle. The lowest that is not floor has the height 0. */
    record Cell(int x, int up, int z) {
    }

    /**
     * A way from one sector into another.
     *
     * @param step in front of it, on the side of whoever may go
     */
    record Door(int from, int to, @NotNull List<Cell> cells, @NotNull Spot step) {

        /** Whether a place is in it. */
        boolean has(double x, double z) {
            return cells.stream().anyMatch(cell -> cell.up == 0 && Math.abs(cell.x - x) <= 0.5 && Math.abs(cell.z - z) <= 0.5);
        }
    }

    private final double[] walls;
    private final int sectors;

    private StrixGamesPlan(int duels) {
        sectors = Math.clamp(duels, 1, MOST);
        walls = WALLS[sectors - 1];
    }

    static @NotNull StrixGamesPlan of(int duels) {
        return new StrixGamesPlan(duels);
    }

    int sectors() {
        return sectors;
    }

    @NotNull List<Double> walls() {
        return Arrays.stream(walls).boxed().toList();
    }

    boolean isDivided() {
        return walls.length > 0;
    }

    /** The sector of a place. The borders are the middles of the walls, so every place belongs to exactly one. */
    int sectorAt(double x, double z) {
        double angle = Math.toDegrees(Math.atan2(x, -z));
        if (angle < 0) angle += 360;
        for (int i = walls.length - 1; i >= 0; i--) if (angle >= walls[i]) return i;
        return sectors - 1;
    }

    /**
     * Whether a place belongs to the zone of a sector. Other groups fight in the same world, so it has to end somewhere.
     *
     * @param up from the floor of the arena
     */
    boolean isZone(int sector, double x, double up, double z) {
        return isArena(x, up, z) && sectorAt(x, z) == sector;
    }

    boolean isArena(double x, double up, double z) {
        return Math.hypot(x, z) <= ARENA && Math.abs(up) < SKY;
    }

    /** The angle in the middle of a sector. A single player begins opposite her. */
    double middle(int sector) {
        if (!isDivided()) return 180;
        return (walls[sector] + width(sector) / 2) % 360;
    }

    double width(int sector) {
        if (!isDivided()) return 360;
        double next = walls[(sector + 1) % walls.length];
        return (next - walls[sector] + 360) % 360;
    }

    /** Where the player of a sector begins. */
    @NotNull Spot start(int sector) {
        return Spot.at(middle(sector), START);
    }

    /** Where the gladiator rises out of the sand. */
    @NotNull Spot rises(int sector) {
        return isDivided() ? Spot.at(middle(sector), RISES) : new Spot(0, 0);
    }

    /** What the gladiator goes back to. */
    @NotNull Spot guards(int sector) {
        return isDivided() ? Spot.at(middle(sector), GUARDS) : new Spot(0, 0);
    }

    double leash() {
        return LEASHES[sectors - 1];
    }

    // -- What is built

    private static double along(double x, double z, double angle) {
        Spot way = Spot.at(angle, 1);
        return x * way.x + z * way.z;
    }

    private static double aside(double x, double z, double angle) {
        Spot way = Spot.at(angle, 1);
        return Math.abs(x * way.z - z * way.x);
    }

    private boolean isAtWall(double x, double z, double half) {
        for (double wall : walls) if (along(x, z, wall) > 0 && aside(x, z, wall) <= half) return true;
        return false;
    }

    /** Whether something is built on this column of the floor. */
    boolean isBuilt(int x, int z) {
        double away = Math.hypot(x, z);
        return isDivided() && (away <= PLINTH || away <= OUTER && isAtWall(x, z, HALF_WALL));
    }

    /** Whether somebody at this place is in the middle of what is built, and not only close to it. */
    boolean isInside(double x, double z) {
        return isBuilt((int) Math.round(x), (int) Math.round(z));
    }

    private interface Columns {
        boolean has(int x, int z);
    }

    private static List<Cell> cells(int from, int to, Columns columns) {
        List<Cell> cells = new ArrayList<>();
        int most = (int) OUTER;
        for (int up = from; up < to; up++) {
            for (int x = -most; x <= most; x++) for (int z = -most; z <= most; z++) if (columns.has(x, z)) cells.add(new Cell(x, up, z));
        }
        return cells;
    }

    /** The plinth and the walls, from the ground up. */
    @NotNull List<Cell> stone() {
        List<Cell> stone = new ArrayList<>(cells(0, PLINTH_HEIGHT, this::isBuilt));
        stone.addAll(cells(PLINTH_HEIGHT, HEIGHT, (x, z) -> isBuilt(x, z) && Math.hypot(x, z) > PLINTH));
        return stone;
    }

    /** What nobody sees and nobody gets through, above the plinth and between the gratings. */
    @NotNull List<Cell> sheet() {
        if (!isDivided()) return List.of();
        List<Cell> sheet = new ArrayList<>(cells(PLINTH_HEIGHT, CLOSED, (x, z) -> Math.hypot(x, z) <= PLINTH && Math.hypot(x, z) > PLINTH - 1.5));
        sheet.addAll(cells(HEIGHT, CLOSED, (x, z) -> {
            double away = Math.hypot(x, z);
            return away > PLINTH && away <= OUTER && isAtWall(x, z, HALF_SHEET);
        }));
        return sheet;
    }

    /** The middle of each grating on a wall. They look along {@link #walls} turned by 90 degrees. */
    @NotNull List<Spot> grates(int wall) {
        List<Spot> grates = new ArrayList<>();
        for (double along = PLINTH + GRATE / 2; along < OUTER - GRATE / 2; along += GRATE) grates.add(Spot.at(walls[wall], along));
        return grates;
    }

    // -- Where somebody can stand

    /** Whether somebody stands in this sector and touches neither its walls nor the plinth. */
    boolean isClear(int sector, double x, double z) {
        return sectorAt(x, z) == sector && (!isDivided() || Math.hypot(x, z) >= INNER_CLEAR - 0.01 && !isAtWall(x, z, CLEAR - 0.01));
    }

    /** The closest place where they do not touch anything, more or less. */
    @NotNull Spot free(int sector, double x, double z) {
        if (isClear(sector, x, z)) return new Spot(x, z);
        double away = Math.clamp(Math.hypot(x, z), INNER_CLEAR, OUTER_CLEAR);
        double half = width(sector) / 2, room = half - Math.toDegrees(Math.asin(CLEAR / away));
        double off = ((Math.toDegrees(Math.atan2(x, -z)) - middle(sector)) % 360 + 540) % 360 - 180;
        return Spot.at(middle(sector) + Math.clamp(off, -room, room), away);
    }

    // -- Doors

    /**
     * The way from one sector into another. Beside the plinth if they share a wall, and otherwise through the plinth.
     *
     * @param x where whoever wants to go stands, and z as well. With two sectors there are two walls to choose from
     */
    @NotNull Door door(int from, int to, double x, double z) {
        double nearest = Double.MAX_VALUE;
        int shared = -1;
        for (int wall = 0; wall < walls.length; wall++) {
            int before = (wall + sectors - 1) % sectors;
            if (!(before == from && wall == to || before == to && wall == from)) continue;
            Spot door = Spot.at(walls[wall], (DOOR_FROM + DOOR_TO) / 2);
            double away = Math.hypot(door.x - x, door.z - z);
            if (away >= nearest) continue;
            nearest = away;
            shared = wall;
        }
        if (shared < 0) return tunnel(from, to);
        double wall = walls[shared];
        List<Cell> cells = cells(0, DOOR_HEIGHT, (cx, cz) -> isBuilt(cx, cz) && Math.hypot(cx, cz) > PLINTH
                && along(cx, cz, wall) >= DOOR_FROM && along(cx, cz, wall) <= DOOR_TO && aside(cx, cz, wall) <= HALF_WALL);
        // The sector after a wall is the one clockwise of it.
        double side = shared == from ? 90 : -90;
        Spot door = Spot.at(wall, (DOOR_FROM + DOOR_TO) / 2), out = Spot.at(wall + side, DOORSTEP);
        return new Door(from, to, cells, new Spot(door.x + out.x, door.z + out.z));
    }

    private Door tunnel(int from, int to) {
        double way = middle(from);
        List<Cell> cells = cells(0, TUNNEL_HEIGHT, (x, z) -> Math.hypot(x, z) <= PLINTH && aside(x, z, way) <= HALF_WALL);
        return new Door(from, to, cells, Spot.at(way, PLINTH + 1.9));
    }

    /**
     * The best way to give everybody a place of their own, with as little walking as possible.
     *
     * @param players no more than there are sectors
     * @return the sector of each player
     */
    int[] places(@NotNull List<Spot> players) {
        int[] best = new int[players.size()];
        place(players, new int[players.size()], 0, new boolean[sectors], 0, best, new double[]{Double.MAX_VALUE});
        return best;
    }

    private void place(List<Spot> players, int[] now, int next, boolean[] taken, double walked, int[] best, double[] least) {
        if (walked >= least[0]) return;
        if (next == now.length) {
            least[0] = walked;
            System.arraycopy(now, 0, best, 0, now.length);
            return;
        }
        for (int sector = 0; sector < sectors; sector++) {
            if (taken[sector]) continue;
            taken[sector] = true;
            now[next] = sector;
            Spot start = start(sector), player = players.get(next);
            // Squared, so that nobody has to cross the whole arena to save the others a few steps.
            place(players, now, next + 1, taken, walked + Math.pow(start.x - player.x, 2) + Math.pow(start.z - player.z, 2), best, least);
            taken[sector] = false;
        }
    }

    // -- Health

    /**
     * The health that Strix has against a full group. In a dungeon she has less against a small one, but one player always
     * has to break one gladiator alone.
     *
     * @param health    what she has against this group
     * @param perPlayer how much every further player gives her, as a share of what she has against one
     * @param group     how many they are
     */
    static double fullHealth(double health, double perPlayer, int group) {
        return health * (1 + perPlayer * (MOST - 1)) / (1 + perPlayer * (Math.clamp(group, 1, MOST) - 1));
    }
}
