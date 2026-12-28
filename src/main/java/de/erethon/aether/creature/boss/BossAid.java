package de.erethon.aether.creature.boss;

/** What whoever runs the fight lends a boss besides the players. A boss in the world has nobody who does. */
public interface BossAid {

    /** @return whether there are any enemies it can call */
    boolean hasHelpers();

    /**
     * Lets a group of enemies come. If there are many already, it waits for the next call.
     *
     * @param strong whether one of them is an elite
     */
    void callHelpers(boolean strong);

    /** Its helpers stand still for that many ticks. */
    void holdHelpers(int ticks);
}
