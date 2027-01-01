package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

/**
 * What can be set for the Gilded: boss.skulls and boss.crystals of a mob.
 *
 * @param skullTicks from the skulls on the ground until they kill
 * @param crystal    each of the crystals that give him his spells
 */
public record GildedSettings(int skullTicks, HelperStats crystal) {

    public static final MobSettings SETTINGS = MobSettings.builder()
            .group("Skulls on the ground")
            .number("boss.skulls.seconds", "Skulls kill after (seconds)", 4, 1, 20, 0.1, "How long players have to leave the skulls on the ground.")
            .group("Crystals", "Gilded_Crystal_Cross", "Gilded_Crystal_Tide", "Gilded_Crystal_Scales", "Gilded_Crystal_Spears", "Gilded_Crystal_Seal", "Gilded_Crystal_Burden")
            .helper("boss.crystals.", "a crystal", "the Gilded", 4, 0)
            // They are as large as their blows, and it is their thread that breaks.
            .group("Hands", "Gilded_Hand_Left", "Gilded_Hand_Right")
            .build();

    /** @param mob the configuration of a mob, or null for what is usual */
    public static GildedSettings of(ConfigurationSection mob) {
        return new GildedSettings(SETTINGS.ticks(mob, "boss.skulls.seconds"), SETTINGS.helper(mob, "boss.crystals."));
    }
}
