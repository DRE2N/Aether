package de.erethon.aether.creature.moves;

/** One thing that a {@link MovesetMob} can do. The ticks are those of its animation. */
public interface Move {

    String animation();

    /** Length of the animation. */
    int ticks();

    /** The tick at which it does something to others. Everything before that is a warning. */
    int actsAt();

    /** At least that many ticks until it does the same again. */
    int rest();

    /** Before this tick, a heavy blow stops it. */
    int interruptibleUntil();

    /** A blow that takes this share of its health away is heavy enough for that. With 0, every blow is. */
    default double heavyBlow() {
        return 0.12;
    }

    /** Whether it keeps somebody away, and so comes before all others and does not wait for them. */
    default boolean isUrgent() {
        return false;
    }
}
