package de.erethon.aether.creature.hellhound;

import de.erethon.aether.creature.moves.Move;

/** What a {@link Hellhound} can do besides biting. The ticks are those of the animations, which are the same for all kinds. */
enum HellhoundMove implements Move {

    /** Crouches and leaps at the place where its prey stood a moment ago. */
    POUNCE("pounce", 32, 21, 130),
    /** Breathes fire while its head turns from its right to its left. */
    BREATH("breath", 40, 14, 200),
    /** Makes the pack furious, unless somebody hits it before it has raised its head. */
    HOWL("howl", 48, 17, 500);

    /** Tick at which it leaps off and at which its paws are on the ground again. */
    static final int LEAPS_AT = 10;
    static final int LANDS_AT = 21;
    /** Tick from which on it no longer follows its prey, so that there is time to step aside. */
    static final int POUNCE_AIMS_UNTIL = 7;
    static final int BREATH_AIMS_UNTIL = 9;
    /** The fire goes on from the tick at which it begins until this one. */
    static final int BREATH_ENDS = 30;
    /** How far its head turns to each side while it breathes fire, in degrees. */
    private static final double SWING = 27;
    /** How wide the fire is to each side of its head at any moment. */
    private static final double FLAME = 14;

    private final String animation;
    private final int ticks;
    private final int actsAt;
    private final int rest;

    HellhoundMove(String animation, int ticks, int actsAt, int rest) {
        this.animation = animation;
        this.ticks = ticks;
        this.actsAt = actsAt;
        this.rest = rest;
    }

    @Override
    public String animation() {
        return animation;
    }

    @Override
    public int ticks() {
        return ticks;
    }

    @Override
    public int actsAt() {
        return actsAt;
    }

    @Override
    public int rest() {
        return rest;
    }

    /** It has to be hit before it howls. Nothing else stops it but a stun. */
    @Override
    public int interruptibleUntil() {
        return this == HOWL ? actsAt : 0;
    }

    @Override
    public double heavyBlow() {
        return 0;
    }

    /** @return where the head points in that tick of the breath, in degrees to its right */
    static double headAt(int tick) {
        double share = Math.clamp((tick - BREATH.actsAt) / (double) (BREATH_ENDS - BREATH.actsAt), 0, 1);
        return SWING - 2 * SWING * share;
    }

    /** The whole area of the breath, from one side to the other. */
    static double breathAngle() {
        return 2 * (SWING + FLAME);
    }

    /**
     * @param forward how far somebody stands in front of its mouth
     * @param right   how far they stand to its right
     * @param reach   of the fire
     * @return whether the fire is at that place in that tick of the breath
     */
    static boolean burns(int tick, double forward, double right, double reach) {
        if (Math.hypot(forward, right) > reach) return false;
        return Math.abs(Math.toDegrees(Math.atan2(right, forward)) - headAt(tick)) <= FLAME;
    }
}
