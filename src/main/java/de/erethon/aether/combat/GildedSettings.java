package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

/**
 * What can be set for the Gilded: boss.skulls, boss.consecration and boss.crystals of a mob.
 *
 * @param skullTicks  from the skulls on the ground until they kill
 * @param stopShare   damage that stops the consecration, as a share of his health
 * @param stopControl control skills that stop it without any damage, compared with other scenes that can be stopped
 * @param crystal     each of the crystals that give him his spells
 */
public record GildedSettings(int skullTicks, double stopShare, double stopControl, HelperStats crystal) {

    public static final MobSettings SETTINGS = MobSettings.builder()
            .multiplier()
            .attacks("His blade")
            .attack("wide", "Wide swing", 80, 29, "A sweep in front of him.")
            .attack("cleave", "Cleaver", 130, 40, "A long line in front of him.")
            .attack("backhand", "Backhand", 60, 16, "Behind him.")
            .attack("stomp", "Stomp", 80, 28, "All around him.")
            .attack("thrust", "Thrust", 90, 24, "He dashes forward and hits whoever is in his way.")
            .attack("turn", "Dash out of a corner", 60, 18, "Whoever he runs through.")
            .attack("four", "Last of four blows", 130, 110, "The three before it take 60 % of that.")
            .attack("ring", "Ring of gold", 70, 25, "Follows his blade, 5 to 11 blocks away.")
            .attack("crack", "Cracks of gold", 80, 20, "Three lines that follow his cleaver.")
            .attack("trail", "Burning gold, twice a second", 10, 0, "Where he has dashed, and where a seal has broken.")
            .attacks("Spells and rites")
            .attack("judgement", "Judgement", 200, 80, "Hits everybody who does not stand behind a pillar. Neither armor nor a dodge helps, so from 100 on it always kills.")
            .attack("consecration", "Consecration", 120, 160, "Hits everybody unless the group stops it. A dodge at the right moment helps.")
            .attack("tide", "Golden tide", 70, 40, "Rings around the middle, one after the other.")
            .attack("spear", "Spear", 60, 24, "Three volleys where players stand.")
            .attack("seal", "Seal on somebody else", 70, 100, "For everybody close to whoever carries it.")
            .attack("sealOwn", "Seal on its carrier", 30, 100, "Cannot be avoided.")
            .attacks("The hovering sun")
            .attack("shard", "Shattered crystal", 50, 30, "Around a crystal that has just been broken.")
            .attack("shock", "Shock", 50, 30, "Around the middle when he rises.")
            .attack("cross", "Cross", 90, 40, "Rays through the middle that turn step by step.")
            .attack("scales", "Scales", 90, 60, "One half of the hall and then the other.")
            .attack("sunset", "Sunset", 145, 60, "Hits everybody at the end of a round. A dodge at the right moment helps.")
            .attack("fall", "His fall", 80, 30, "Below him.")
            .attack("grip", "Grip", 120, 80, "Crushes whoever he holds, unless others free them.")
            .attacks("His hands")
            .attack("hammer", "Hammer", 90, 46, "A hand falls on somebody.")
            .attack("fist", "Fist", 90, 32, "A hand falls on somebody.")
            .attack("sweep", "Sweeping hand", 70, 42, "Carries along whoever it hits.")
            .attack("clap", "Clap", 120, 40, "Between both hands.")
            .attack("handWave", "Wave after the clap", 70, 20, "Lines away from it.")
            .attack("slam", "Both hands", 80, 28, "Beside him.")
            .attack("grab", "Grab", 20, 40, "Holds whoever it catches for the grip.")
            .group("Skulls on the ground")
            .number("boss.skulls.seconds", "Skulls kill after (seconds)", 4, 1, 20, 0.1, "How long players have to leave the skulls on the ground.")
            .group("Stopping the consecration")
            .number("boss.consecration.healthPercent", "Damage that stops it (%)", 3.5, 0.1, 20, 0.1,
                    "Share of his health that players have to take within its 8 seconds. Damage and control skills add up.")
            .number("boss.consecration.controlPercent", "Control skills that stop it (%)", 300, 10, 1000, 10,
                    "Compared with what stops other bosses. Higher means that control skills count less. At 100 a few of them stop it without any damage.")
            .group("Crystals", "Gilded_Crystal_Cross", "Gilded_Crystal_Tide", "Gilded_Crystal_Scales", "Gilded_Crystal_Spears", "Gilded_Crystal_Seal", "Gilded_Crystal_Burden")
            .helper("boss.crystals.", "a crystal", "the Gilded", 5, 0)
            // They are as large as their blows, and it is their thread that breaks.
            .group("Hands", "Gilded_Hand_Left", "Gilded_Hand_Right")
            .build();

    /** @param mob the configuration of a mob, or null for what is usual */
    public static GildedSettings of(ConfigurationSection mob) {
        return new GildedSettings(SETTINGS.ticks(mob, "boss.skulls.seconds"), SETTINGS.share(mob, "boss.consecration.healthPercent"),
                SETTINGS.share(mob, "boss.consecration.controlPercent"), SETTINGS.helper(mob, "boss.crystals."));
    }
}
