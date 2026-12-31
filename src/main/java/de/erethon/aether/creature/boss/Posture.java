package de.erethon.aether.creature.boss;

/**
 * How hard it is to make a boss kneel. Kneeling has to stay something special, so every time in the same part of a fight
 * takes more than the one before.
 */
final class Posture {

    /** What a break takes compared with the share of its health and the points of control that a boss is made for. */
    private static final double STURDY = 1.6;
    private static final double TOUGHER = 1.5;
    private static final double TOUGHEST = 3;

    /**
     * Points of control skills that break a boss without any damage, if one player fights it, before {@link #resistance}
     * makes that harder. Skills have 5 to 60.
     */
    private static final double BREAKING_CONTROL = 300;
    /** The same for a scene that can be stopped. There is less time for it, and in a dungeon fewer players come to do it. */
    private static final double STOPPING_CONTROL = 150;
    private static final double STOPPING_CONTROL_IN_DUNGEONS = 75;
    /** Every further player makes these higher by this share, as they bring their own skills. */
    private static final double CONTROL_PER_PLAYER = 0.5;

    private int breaks;

    /** @return how many times as much as the boss is made for it takes to break it now */
    double resistance() {
        return STURDY * Math.min(TOUGHEST, Math.pow(TOUGHER, breaks));
    }

    /** @return the points of control skills for the whole bar, before {@link #resistance} */
    static double controlToBreak(int players) {
        return BREAKING_CONTROL * share(players);
    }

    /** @return the points of control skills that stop a scene, which does not get harder with every break */
    static double controlToStop(int players, boolean inDungeon) {
        return (inDungeon ? STOPPING_CONTROL_IN_DUNGEONS : STOPPING_CONTROL) * share(players);
    }

    private static double share(int players) {
        return 1 + CONTROL_PER_PLAYER * Math.max(0, players - 1);
    }

    void broken() {
        breaks++;
    }

    /** Another part of the fight begins. */
    void reset() {
        breaks = 0;
    }
}
