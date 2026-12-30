package de.erethon.aether.creature.boss;

/** A porcelain figure of Strix. It stands still in its niche until her stare wakes it. */
interface StrixGuardian {

    /** Steps out of the niche and starts to fight. Does nothing if it is already awake. */
    void wake();

    /** Whether it has left its niche. */
    boolean awake();

    /** Whether it still fights: awake and not yet shattered. */
    boolean fights();
}
