package de.erethon.aether.combat;

import de.erethon.hecate.progression.ExperienceReward;

/** How much of a level a defeated creature is worth. */
public final class MobExperience {

    private static final double LEAST = 0.5;
    private static final double MOST = 40;

    private MobExperience() {
    }

    /**
     * @param health         health of the creature
     * @param ordinaryHealth health of an ordinary creature of that level
     */
    public static double share(double health, double ordinaryHealth) {
        double toughness = ordinaryHealth > 0 && Double.isFinite(health) ? health / ordinaryHealth : 1;
        return ExperienceReward.KILL * Math.clamp(toughness, LEAST, MOST);
    }
}
