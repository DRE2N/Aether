package de.erethon.aether.creature.boss;

import org.bukkit.Location;

import java.util.List;

/** What the {@link LeshyBoss} can do, and when. The animations are made for exactly these ticks. */
final class LeshyMoves {

    /** The parts of the fight, by the number of thresholds he has passed. */
    static final int ESCALATION = 1;
    static final int DESPAIR = 2;

    private static final double[] THRESHOLDS = {0.5, 0.2};

    /** Animations outside of the moves, during which he does nothing else. */
    static final int RISE_TICKS = 84;
    static final int STAGGER_TICKS = 80;
    static final int BLINK_OUT_TICKS = 12;
    static final int BLINK_IN_TICKS = 14;
    static final int CALL_TICKS = 70;
    /** Frame of the call in which a totem wakes or the wolves come. */
    static final int CALL_AT = 50;
    static final int ROAR_TICKS = 50;
    /** Frame of the roar in which the rotten vines break out. */
    static final int ROT_AT = 24;
    static final int ROT_WARNING = 20;

    static final int ROOTS_MARKED = 8;
    static final int ROOTS_HIT = 30;
    static final double ROOTS_RADIUS = 2.2;
    static final int CROWS_LEAVE = 12;
    static final int CROWS_ARRIVE = 34;

    static final int THORNS_WARNING = 20;

    /** Thorns around him, and the frame in which their mark appears. */
    record Ring(int marked, double inner, double outer) {

        int hits() {
            return marked + THORNS_WARNING;
        }
    }

    static final List<Ring> RINGS = List.of(new Ring(10, 0, 4.5), new Ring(18, 4.5, 8.5), new Ring(26, 8.5, 12.5));

    // LeshyBoss brings every move that is never chosen by chance, because it needs a time, a target or nobody in his roots.
    private static final BossForm FORM = BossForm.of("waldschrat",
                    BossMove.of("claw", 56, 0, 5, 14, Strike.sweep(18, 5, 140, 0.22), Strike.sweep(32, 5, 140, 0.22)).aims(20, 28),
                    BossMove.of("slam", 60, 0, 7, 16, Strike.circle(26, 3.2, 3, 0.45)).often(0).rests(140),
                    BossMove.of("roots", 52, 0, 24, ROOTS_HIT).often(0),
                    BossMove.of("crows", 50, 8, 28, CROWS_LEAVE).often(0),
                    BossMove.of("ambush", 40, 0, 40, 8, Strike.line(14, 5, 2.5, 0.3)).often(0).dash(8, 14, 1.2),
                    BossMove.of("thorns", 80, 0, 12.5, 0).often(0).phases(ESCALATION, DESPAIR),
                    BossMove.of("frenzy", 92, 0, 5, 10, Strike.sweep(16, 5, 140, 0.2), Strike.sweep(34, 5, 140, 0.2), Strike.circle(56, 3.5, 0, 0.35))
                            .aims(18, 28).aims(38, 48).often(4).phases(DESPAIR, DESPAIR))
            .walks(1, 3.2, 8).pauses(24).staggers(STAGGER_TICKS).sounds("minecraft:entity.creaking.attack", "minecraft:entity.player.attack.strong");

    private static final double REGEN_ALONE = 0.05;

    static BossForm form() {
        return FORM;
    }

    static double[] thresholds() {
        return THRESHOLDS.clone();
    }

    /** @param size of his model */
    static Cover.Dash ambush(double size) {
        BossMove ambush = FORM.move("ambush");
        BossMove.Dash dash = ambush.dash();
        return new Cover.Dash(dash.speed() * (dash.to() - dash.from()) * size, ambush.strikes().getFirst().reach() * size);
    }

    /** @return whether somebody has got from one place to the other in a way that nothing holds */
    static boolean isFar(Location from, Location to, double blocks) {
        return from.getWorld() != to.getWorld() || Math.hypot(Math.hypot(to.getX() - from.getX(), to.getY() - from.getY()), to.getZ() - from.getZ()) > blocks;
    }

    /** @return ticks until he vanishes again. In the end he stays and fights. */
    static int blinkTicks(double seconds, int phase) {
        return (int) Math.round(seconds * 20 * (phase >= DESPAIR ? 2 : 1));
    }

    /** @return how many players the roots grab for at once */
    static int snared(int phase) {
        return phase >= ESCALATION ? 3 : 1;
    }

    /** @return percent of his health that he gets back in a second */
    static double regen(int awake, double perTotem) {
        return awake == 0 ? REGEN_ALONE : awake * perTotem;
    }

    /**
     * What one tick of healing makes of his health. It never leads back to a part of the fight that is over, and never
     * takes back that the next part has been reached.
     *
     * @param percent of his health in a second
     */
    static double heal(double health, double most, int phase, double percent) {
        if (phase < THRESHOLDS.length && health <= THRESHOLDS[phase] * most) return health;
        double cap = phase == 0 ? most : THRESHOLDS[phase - 1] * most;
        return Math.max(health, Math.min(cap, health + most * percent / 100 / 20));
    }

    /** @return the direction in radians that is farthest from all of these */
    static double awayFrom(List<Double> angles) {
        double best = 0, most = -1;
        for (int degrees = 0; degrees < 360; degrees += 5) {
            double angle = Math.toRadians(degrees);
            double closest = angles.stream().mapToDouble(other -> Math.abs(Math.IEEEremainder(angle - other, 2 * Math.PI))).min().orElse(0);
            if (closest <= most) continue;
            most = closest;
            best = angle;
        }
        return best;
    }

    private LeshyMoves() {
    }
}
