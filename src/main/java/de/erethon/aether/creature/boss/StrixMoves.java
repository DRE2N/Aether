package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/** What {@link StrixBoss} can do, and where it lands. The animations are made for exactly these ticks. */
final class StrixMoves {

    // -- On the perch

    static final int RISE = 60;
    /** She sits. */
    static final int RISE_SITS = 30;
    static final int GAVEL = 40;
    static final int GAVEL_AT = 16;
    static final int HURT = 24;
    static final int SHATTER = 50;
    static final int SHATTER_AT = 20;
    static final int SCORN = 40;
    static final int WAKE = 50;
    static final int WAKE_AT = 24;
    static final int GAZE = 70;
    static final int BLINK = 30;

    // -- Down to the arena

    static final int LEAVE = 40;
    static final int LEAVE_OFF = 20;
    /** She touches the ground that many ticks after she has begun to leave. */
    static final int TOUCHES = 64;
    static final int LAND = 50;
    static final int LAND_AT = 10;

    // -- On the ground

    /** Between two attacks, and when less than half of her is left. */
    static final int PAUSE = 16;
    static final int PAUSE_IN_WRATH = 10;
    static final int POUNCE_FOLLOWS = 18;
    static final int POUNCE_AT = 28;
    static final double POUNCE_RADIUS = 3;
    static final int POUNCE_FREE = 58;
    /** Longer jumps would look as if somebody pulled her. */
    static final double POUNCE_FAR = 14;
    static final int FAN_AIMS = 14;
    static final int FAN_AT = 28;
    static final int FAN_LANES = 5;
    static final double FAN_GAP = 24;
    static final double FAN_LENGTH = 12;
    static final double FAN_WIDTH = 1.7;
    static final int NIGHT_AT = 24;
    static final int SUMMON_AT = 20;
    static final List<Integer> HAMMER = List.of(20, 44, 68);
    static final int TAKEOFF = 30;
    static final int TAKEOFF_OFF = 16;
    static final int CRASH_AT = 6;
    static final int CRASH_LIES = 66;
    /** How far beside the middle a dive passes at most. */
    static final double DIVE_ASIDE = 12;
    static final int STAGGER = 90;
    /** She turns twice: first the circle around her, then the ring outside of it. */
    static final int WHIRL_AT = 24;
    static final int WHIRL_RING_AT = 44;
    private static final double WHIRL_INNER = 5.5;
    private static final double WHIRL_OUTER = 10.9;
    /** She screeches, and the feathers begin to fall. */
    static final int RAIN_AT = 20;
    /** From then on the beginning of the ray does not follow anybody any more. */
    static final int BEAM_AIMS = 10;
    /** The ray burns from one frame to the other. */
    static final int BEAM_FROM = 30;
    static final int BEAM_UNTIL = 90;

    /** The rings of the hammer: how wide they are, and how many ticks each needs to get to the next. */
    static final double RING = 3;
    static final int RING_TICKS = 4;
    static final int RINGS = 8;

    /**
     * Distances are for the model in its normal size, and she is drawn 1.15 times as large. What comes at its own time is
     * never chosen by chance. Damage is what the attacks are made for, and the finale multiplies it. Whether something
     * follows is up to StrixFinale.
     */
    static final BossForm OWL = BossForm.of("strix",
                    BossMove.of("sweep", 64, 0, 5.2, 22, Strike.sweep(34, 5.7, 170, 0.4)).often(3).then(50, "peck", "lookback", "pounce", "fan"),
                    BossMove.of("peck", 44, 0, 3.6, 10, Strike.line(18, 3.2, 1.8, 0.3)).often(3).then(26, "peck2"),
                    BossMove.of("peck2", 44, 0, 3.6, 5, Strike.line(14, 3.2, 1.8, 0.3)).often(0).then(26, "lookback", "sweep", "pounce", "fan"),
                    BossMove.of("pounce", 76, 5.2, 12.2, POUNCE_FOLLOWS, Strike.circle(POUNCE_AT, POUNCE_RADIUS, 0, 0.45)).unmarked().often(3).rests(105)
                            // As soon as her claws are free again.
                            .then(POUNCE_FREE, "pounce"),
                    // Who is hit by a feather is up to StrixFinale.
                    BossMove.of("fan", 60, 5, 16, FAN_AIMS).often(2).rests(84).then(46, "sweep", "peck", "pounce"),
                    BossMove.of("lookback", 44, 0, 5, 0, Strike.behind(16, 5.1, 120, 0.3)).only(BossMove.Purpose.BEHIND).often(2).rests(63).then(32, "sweep", "peck", "pounce", "fan"),
                    BossMove.of("whirl", 70, 0, 6, 0, Strike.circle(WHIRL_AT, WHIRL_INNER, 0, 0.367), Strike.ring(WHIRL_RING_AT, WHIRL_INNER, WHIRL_OUTER, 0.367)).often(0).rests(170),
                    BossMove.of("rain", 56, 0, 0, 0).often(0),
                    BossMove.of("beam", 100, 0, 0, BEAM_AIMS).often(0),
                    BossMove.of("gaze", GAZE, 0, 0, 0).often(0),
                    BossMove.of("night", 50, 0, 0, 0).often(0),
                    BossMove.of("verdict", 90, 0, 0, 0).often(0),
                    BossMove.of("summon", 44, 0, 0, 0).often(0),
                    BossMove.of("crash", 100, 0, 0, 0).often(0).opening())
            .walks(1, 2.6, 8).pauses(PAUSE).staggers(STAGGER).sounds("minecraft:entity.ender_dragon.flap", "minecraft:entity.player.attack.strong");

    /** Whether a part of her body is gone, because the trial of its hall was passed. */
    static boolean isInsignia(@NotNull String bone, int hall) {
        return switch (hall) {
            case StrixHalls.LIBRARY -> bone.equals("folio") || bone.equals("chain");
            case StrixHalls.COURT -> bone.equals("gavel");
            default -> bone.equals("laurel") || bone.equals("guard_r") || bone.equals("guard_l");
        };
    }

    /** The ways of her feathers, from one side to the other. */
    static @NotNull List<Vector> fan(@NotNull Vector facing) {
        List<Vector> ways = new ArrayList<>();
        for (int i = 0; i < FAN_LANES; i++) ways.add(facing.clone().rotateAroundY(Math.toRadians(FAN_GAP * (i - (FAN_LANES - 1) / 2.0))));
        return ways;
    }

    /** Frame of the verdict in which a ring lands. */
    static int ringAt(int blow, int ring) {
        return HAMMER.get(blow) + ring * RING_TICKS;
    }

    /**
     * Where a dive begins and ends: a straight way through a place, from one side of the hall to the other. It is always
     * equally long.
     *
     * @param reach how far both are from the point of the way that is closest to the middle
     */
    static @NotNull List<Location> dive(@NotNull Location middle, @NotNull Location through, @NotNull Vector way, double reach) {
        Vector flat = way.clone().setY(0).normalize();
        Vector away = through.toVector().subtract(middle.toVector()).setY(0);
        Location closest = middle.clone().add(away.subtract(flat.clone().multiply(away.dot(flat))));
        return List.of(closest.clone().subtract(flat.clone().multiply(reach)), closest.clone().add(flat.clone().multiply(reach)));
    }

    /**
     * The direction of a dive through a place: anywhere from the middle of the hall, but across the hall from its edge, or
     * the way would run along the wall.
     *
     * @param roll from -1 to 1
     */
    static @NotNull Vector diveWay(@NotNull Location middle, @NotNull Location through, double roll) {
        Vector inwards = middle.toVector().subtract(through.toVector()).setY(0);
        double away = inwards.length();
        if (away < 1) return StrixHalls.way(180 * roll);
        double most = away <= DIVE_ASIDE ? 90 : Math.toDegrees(Math.asin(DIVE_ASIDE / away));
        return inwards.normalize().rotateAroundY(Math.toRadians(most * roll));
    }

    /** From one place to another, on a curve that is that much higher in its middle. */
    static @NotNull Location between(@NotNull Location from, @NotNull Location to, double part, double arch) {
        double t = Math.clamp(part, 0, 1);
        return from.clone().add(to.clone().subtract(from).multiply(t)).add(0, 4 * arch * t * (1 - t), 0);
    }

    static double soft(double part) {
        double t = Math.clamp(part, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static float yaw(@NotNull Vector way) {
        return (float) Math.toDegrees(Math.atan2(-way.getX(), way.getZ()));
    }

    private StrixMoves() {
    }
}
