package de.erethon.aether.creature.boss;

/**
 * One moment of an animation at which a weapon can hit.
 *
 * @param tick   frame of the animation
 * @param reach  how far it reaches from the middle of the boss, in blocks
 * @param size   opening in degrees for a sweep to the front or behind, width in blocks for a line, radius of the safe middle
 *               for a ring, unused for a circle
 * @param ahead  how far in front of the boss the area begins, for circles their middle
 * @param part   share of the damage of its move, see {@link ActionBoss#damageOf}. Only moves with blows of different strength need it
 * @param push   speed at which it throws them away
 */
public record Strike(int tick, Shape shape, double reach, double size, double ahead, double part, double push) {

    public enum Shape { SWEEP, BEHIND, LINE, CIRCLE, RING }

    private static final double PLAYER_RADIUS = 0.3;

    public static Strike sweep(int tick, double reach, double degrees) {
        return new Strike(tick, Shape.SWEEP, reach, degrees, 0, 1, 0.5);
    }

    /** A sweep whose middle lies behind its back. */
    public static Strike behind(int tick, double reach, double degrees) {
        return new Strike(tick, Shape.BEHIND, reach, degrees, 0, 1, 0.5);
    }

    public static Strike line(int tick, double reach, double width) {
        return new Strike(tick, Shape.LINE, reach, width, 0, 1, 0.7);
    }

    public static Strike circle(int tick, double radius, double ahead) {
        return new Strike(tick, Shape.CIRCLE, radius, 0, ahead, 1, 0.6);
    }

    /** Around the boss, but whoever stands closer to it than the inner radius is safe. */
    public static Strike ring(int tick, double inner, double outer) {
        return new Strike(tick, Shape.RING, outer, inner, 0, 1, 0.4);
    }

    /** The same blow with only a part of the damage of its move. */
    public Strike part(double part) {
        return new Strike(tick, shape, reach, size, ahead, part, push);
    }

    /**
     * @param forward how far somebody stands in front of the boss, negative behind it
     * @param aside   how far they stand to one side of that line
     */
    public boolean hits(double forward, double aside) {
        return switch (shape) {
            case SWEEP -> sweeps(forward, aside);
            case BEHIND -> sweeps(-forward, aside);
            case LINE -> forward >= ahead - PLAYER_RADIUS && forward <= reach + PLAYER_RADIUS && Math.abs(aside) <= size / 2 + PLAYER_RADIUS;
            case CIRCLE -> Math.hypot(forward - ahead, aside) <= reach + PLAYER_RADIUS;
            case RING -> Math.hypot(forward, aside) > size && Math.hypot(forward, aside) <= reach + PLAYER_RADIUS;
        };
    }

    private boolean sweeps(double towards, double aside) {
        double distance = Math.hypot(towards, aside);
        return distance <= reach + PLAYER_RADIUS && (distance < 1 || Math.toDegrees(Math.abs(Math.atan2(aside, towards))) <= size / 2);
    }
}
