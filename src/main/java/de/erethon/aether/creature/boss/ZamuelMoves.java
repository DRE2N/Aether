package de.erethon.aether.creature.boss;

/** What the {@link ZamuelBoss} can do, and the flight of whoever he runs into. The animations are made for exactly these ticks. */
final class ZamuelMoves {

    static final BossForm ZAMUEL = BossForm.of("zamuel",
                    BossMove.of("slash", 46, 0, 3.4, 12, Strike.sweep(18, 3.6, 180, 0.35)).often(3),
                    // What brings the others is in ZamuelBoss.
                    BossMove.of("quake", 62, 0, 6.5, 0, Strike.circle(30, 6.5, 0, 0.25)).charged().often(0),
                    BossMove.of("charge", 100, 0, 40, 16).often(0),
                    BossMove.of("bash", 34, 0, 40, 0).often(0),
                    BossMove.of("brake", 44, 0, 40, 0).often(0).opening(),
                    BossMove.of("dome", 44, 0, 40, 14).often(0))
            .walks(1, 2.4, 8).pauses(22).staggers(80).sounds("minecraft:item.trident.throw", "minecraft:entity.player.attack.strong");

    /** How far from where the fight began he can get, in blocks. */
    static final double ARENA = 10.5;

    /** Frames of the charge. */
    static final int RUN_FROM = 16;
    static final int RUN_UNTIL = 86;
    private static final double SLOWEST = 0.18;
    private static final double QUICKER = 0.007;
    private static final double FASTEST = 0.5;
    /** Degrees per tick while he runs. */
    static final float STEERING = 1.2f;
    static final double LANE_WIDTH = 2.6;

    /** For a model of the normal size. */
    private static final double RAM_AHEAD = 1.5;
    private static final double RAM_ASIDE = 1.3;
    /** Somebody right beside his middle is not behind it yet. */
    private static final double RAM_BEHIND = 0.3;
    private static final double RAM_UP = 2.5;

    static final double PUSH_UP = 0.42;
    /** What the ground leaves of the speed in the tick in which somebody takes off. */
    private static final double TAKE_OFF_DRAG = 0.6;
    private static final double AIR_DRAG = 0.91;
    private static final double GRAVITY = 0.08;
    private static final double FALL_DRAG = 0.98;

    /** Blocks that he runs in that frame of the charge. */
    static double speed(int frame) {
        return Math.min(FASTEST, SLOWEST + QUICKER * (frame - RUN_FROM));
    }

    /**
     * Whether somebody stands where his shield is.
     *
     * @param forward how far they are in front of his middle, in blocks as if his model had its normal size
     * @param aside   the same to one side
     * @param up      difference in height, in blocks
     */
    static boolean rams(double forward, double aside, double up) {
        return forward >= -RAM_BEHIND && forward <= RAM_AHEAD && Math.abs(aside) <= RAM_ASIDE && Math.abs(up) <= RAM_UP;
    }

    /** How far somebody is thrown, depending on how far he has run. Even who runs against it flies at least 5 blocks. */
    static double pushDistance(double run) {
        return 7 + 8 * Math.min(1, run / 14);
    }

    /** The horizontal speed that lets a player who stands on the ground land that far away. In the air they fly farther. */
    static double pushSpeed(double distance) {
        // The distance grows with the speed in a straight line.
        return distance / flight(1);
    }

    /** How far a player flies who leaves the ground with this horizontal speed. */
    static double flight(double speed) {
        double way = 0, height = 0, up = PUSH_UP, ahead = speed, drag = TAKE_OFF_DRAG * AIR_DRAG;
        do {
            way += ahead;
            height += up;
            ahead *= drag;
            drag = AIR_DRAG;
            up = (up - GRAVITY) * FALL_DRAG;
        } while (height > 0);
        return way;
    }

    /**
     * @param x      where something is, seen from the middle of a circle
     * @param dirX   a direction of length one
     * @return how far it is to the edge of the circle that way, 0 if it is already behind it
     */
    static double toEdge(double x, double z, double dirX, double dirZ, double radius) {
        double along = x * dirX + z * dirZ;
        double inside = along * along - x * x - z * z + radius * radius;
        return inside < 0 ? 0 : Math.max(0, Math.sqrt(inside) - along);
    }

    private ZamuelMoves() {
    }
}
