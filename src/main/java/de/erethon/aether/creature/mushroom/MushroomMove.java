package de.erethon.aether.creature.mushroom;

import de.erethon.aether.creature.moves.Move;

/** What the mushrooms of the caves can do. The ticks are those of the animations. */
enum MushroomMove implements Move {

    /** Whips its threads over the cap, and pulls whoever they catch. */
    LASH("lash", 34, 14, 110, 14),
    /** Rams its threads into the ground, and roots break out below somebody farther away. */
    ROOTS("root_grip", 46, 12, 200, 34),
    /** Throws a pod that bursts into a cloud of poison. */
    THROW("attack", 44, 20, 70, 20),
    /** Blows dust out of its cap and hops back. */
    PUFF("puff", 30, 12, 140, 0);

    /** Ticks from which on it no longer follows its opponent, so that there is time to step aside. */
    static final int LASH_AIMS_UNTIL = 8;
    static final int ROOTS_AIM_UNTIL = 4;
    static final int THROW_AIMS_UNTIL = 16;
    /** The pod flies for that many ticks, depending on how far it is. */
    static final int SHORTEST_FLIGHT = 10;
    static final int LONGEST_FLIGHT = 20;
    private static final double TICKS_PER_BLOCK = 1.4;

    /** The threads of its animation do not reach any farther. */
    static final double LASH_REACH = 3;
    static final double LASH_WIDTH = 1.2;

    private final String animation;
    private final int ticks;
    private final int actsAt;
    private final int rest;
    private final int interruptibleUntil;

    MushroomMove(String animation, int ticks, int actsAt, int rest, int interruptibleUntil) {
        this.animation = animation;
        this.ticks = ticks;
        this.actsAt = actsAt;
        this.rest = rest;
        this.interruptibleUntil = interruptibleUntil;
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

    @Override
    public int interruptibleUntil() {
        return interruptibleUntil;
    }

    @Override
    public boolean isUrgent() {
        return this == PUFF;
    }

    static int flight(double distance) {
        return (int) Math.clamp(Math.round(distance * TICKS_PER_BLOCK), SHORTEST_FLIGHT, LONGEST_FLIGHT);
    }

    /**
     * @param forward how far somebody stands in front of it
     * @param aside   how far they stand beside its line
     * @param width   of whoever stands there
     */
    static boolean lashes(double forward, double aside, double width, double size) {
        return forward > 0 && forward <= LASH_REACH * size + width / 2 && Math.abs(aside) <= (LASH_WIDTH * size + width) / 2;
    }

    /**
     * How high the pod is above the straight way from the hand to the ground.
     *
     * @param share of the way
     * @param peak  the height in the middle
     */
    static double arc(double share, double peak) {
        return 4 * peak * share * (1 - share);
    }
}
