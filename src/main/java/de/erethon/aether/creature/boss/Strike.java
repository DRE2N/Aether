package de.erethon.aether.creature.boss;

/**
 * One moment of an animation at which a weapon can hit.
 *
 * @param tick   frame of the animation
 * @param reach  how far it reaches from the middle of the boss, in blocks
 * @param size   opening in degrees for a sweep, width in blocks for a line, unused for a circle
 * @param ahead  how far in front of the boss the area begins, for circles their middle
 * @param damage share of the health of whoever it hits
 * @param push   speed at which it throws them away
 */
public record Strike(int tick, Shape shape, double reach, double size, double ahead, double damage, double push) {

    public enum Shape { SWEEP, LINE, CIRCLE }

    private static final double PLAYER_RADIUS = 0.3;

    public static Strike sweep(int tick, double reach, double degrees, double damage) {
        return new Strike(tick, Shape.SWEEP, reach, degrees, 0, damage, 0.5);
    }

    public static Strike line(int tick, double reach, double width, double damage) {
        return new Strike(tick, Shape.LINE, reach, width, 0, damage, 0.7);
    }

    public static Strike circle(int tick, double radius, double ahead, double damage) {
        return new Strike(tick, Shape.CIRCLE, radius, 0, ahead, damage, 0.6);
    }

    /**
     * @param forward how far somebody stands in front of the boss, negative behind it
     * @param aside   how far they stand to one side of that line
     */
    public boolean hits(double forward, double aside) {
        return switch (shape) {
            case SWEEP -> {
                double distance = Math.hypot(forward, aside);
                yield distance <= reach + PLAYER_RADIUS && (distance < 1 || Math.toDegrees(Math.abs(Math.atan2(aside, forward))) <= size / 2);
            }
            case LINE -> forward >= ahead - PLAYER_RADIUS && forward <= reach + PLAYER_RADIUS && Math.abs(aside) <= size / 2 + PLAYER_RADIUS;
            case CIRCLE -> Math.hypot(forward - ahead, aside) <= reach + PLAYER_RADIUS;
        };
    }
}
