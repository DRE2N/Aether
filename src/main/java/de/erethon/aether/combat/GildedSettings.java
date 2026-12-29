package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

/**
 * What can be set for the Gilded: boss.skulls of a mob, shared with Hermes.
 *
 * @param skullTicks from the skulls on the ground until they kill
 */
public record GildedSettings(int skullTicks) {

    private static final String SKULLS = "boss.skulls.seconds";
    private static final double USUAL = 4;
    private static final double MIN = 1;
    private static final double MAX = 20;

    /** @param mob the configuration of a mob, or null for what is usual */
    public static GildedSettings of(ConfigurationSection mob) {
        double seconds = mob == null ? USUAL : Math.clamp(mob.getDouble(SKULLS, USUAL), MIN, MAX);
        return new GildedSettings((int) Math.round(seconds * 20));
    }

    public static List<String> validate(ConfigurationSection mob) {
        if (!mob.contains(SKULLS)) return List.of();
        if (!(mob.get(SKULLS) instanceof Number seconds)) return List.of(SKULLS + " must be a number.");
        return seconds.doubleValue() < MIN || seconds.doubleValue() > MAX ? List.of(SKULLS + " must be between 1 and 20.") : List.of();
    }
}
