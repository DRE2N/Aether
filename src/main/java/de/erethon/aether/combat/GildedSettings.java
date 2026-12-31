package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

/**
 * What can be set for the Gilded: boss.skulls of a mob.
 *
 * @param skullTicks from the skulls on the ground until they kill
 */
public record GildedSettings(int skullTicks) {

    public static final MobSettings SETTINGS = MobSettings.builder()
            .group("Skulls on the ground")
            .number("boss.skulls.seconds", "Skulls kill after (seconds)", 4, 1, 20, 0.1, "How long players have to leave the skulls on the ground.")
            .build();

    /** @param mob the configuration of a mob, or null for what is usual */
    public static GildedSettings of(ConfigurationSection mob) {
        return new GildedSettings(SETTINGS.ticks(mob, "boss.skulls.seconds"));
    }
}
