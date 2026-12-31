package de.erethon.aether.creature.orc;

import de.erethon.aether.creature.moves.Move;

/**
 * What orcs can do besides an ordinary blow. The ticks are those of the animations. Players see a model two ticks late, so
 * weapons do their damage two ticks after they hit something in the animation.
 */
enum OrcMove implements Move {

    /** The berserker leaps at the place where somebody stood a moment ago, both axes first. */
    LEAP("leap", 38, 23, 130, 12),
    /** Brings a tree trunk down with both hands. */
    SLAM("slam", 46, 20, 140, 18),
    /** Steps forward and pushes people away with the shield. */
    BASH("bash", 26, 12, 120, 10),
    /** The chief makes the others furious, unless somebody hits him hard before he has raised his sword. */
    CALL("call", 48, 14, 500, 14),
    /** The spirit of the staff bursts out of the ground below somebody. */
    SPIRIT("cast", 40, 22, 60, 14),
    /** The spirit of the staff closes the wounds of another orc. */
    MEND("cast", 40, 14, 180, 14),
    /** Pushes people away with the staff. */
    SHOVE("attack", 24, 12, 90, 10);

    /** Ticks at which the berserker leaves the ground and at which he is back on it. */
    static final int LEAPS_AT = 12;
    static final int LANDS_AT = 21;
    /** Ticks from which on they no longer follow their opponent, so that there is time to step aside. */
    static final int LEAP_AIMS_UNTIL = 9;
    static final int SLAM_AIMS_UNTIL = 7;
    static final int SPIRIT_AIMS_UNTIL = 10;
    /** The step behind the shield. */
    static final int BASH_STEPS_AT = 5;
    static final int BASH_STANDS_AT = 10;
    /** The spirit leaves the staff at this tick and needs until the move acts to get there. */
    static final int SPIRIT_LEAVES_AT = 14;

    private final String animation;
    private final int ticks;
    private final int actsAt;
    private final int rest;
    private final int interruptibleUntil;

    OrcMove(String animation, int ticks, int actsAt, int rest, int interruptibleUntil) {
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
        return this == SHOVE;
    }
}
