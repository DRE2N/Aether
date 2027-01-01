package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

/**
 * The totems, snares, crows, blinks and wolves of the Leshy: boss.totems, boss.snare, boss.crows, boss.blink and
 * boss.wolves of a mob.
 *
 * @param totemRegenPercentPerSecond what every totem that is awake heals him in a second, in percent of his health
 * @param totemRadius                how far from the middle of the arena they stand, in blocks
 * @param blinkSeconds               time between two blinks
 * @param wolfCount                  wolves that come when no totem can be woken
 */
public record LeshySettings(int totemCount, HelperStats totem, double totemRegenPercentPerSecond, double totemRadius,
                            double snareSeconds, double crowSeconds, double blinkSeconds, int wolfCount, HelperStats wolf) {

    public static final MobSettings SETTINGS = MobSettings.builder()
            .group("Totems", "Waldschrat_Totem")
            .whole("boss.totems.count", "Totems", 3, 0, 6, "They grow around him when the fight begins. Without health they fall asleep, and he can wake them again.")
            .helper("boss.totems.", "a totem", "the Waldschrat", 3, 0)
            .number("boss.totems.regenPercentPerSecond", "Healing by each totem (% per second)", 0.25, 0, 5, 0.05, "Share of his health. Only totems that are awake heal him.")
            .number("boss.totems.radius", "Distance of the totems (blocks)", 14, 5, 22, 1, "From where he rose out of the ground.")
            .group("Magic")
            .number("boss.snare.seconds", "Roots hold for (seconds)", 1.5, 0.5, 5, 0.5, "A dodge frees from them.")
            .number("boss.crows.seconds", "Crows stay for (seconds)", 5, 1, 15, 1, "They hide part of the view. A dodge shakes them off.")
            .number("boss.blink.seconds", "Vanishes every (seconds)", 14, 5, 120, 1, "He comes back behind a tree. Half as often below 20 % of his health.")
            .group("Wolves", "Waldschrat_Wolf")
            .whole("boss.wolves.count", "Wolves at once", 3, 0, 6, "They come when he calls and every totem is awake.")
            .helper("boss.wolves.", "a wolf", "the Waldschrat", 1, 0)
            .build();

    /** @param mob the configuration of a mob, or null for what is usual */
    public static LeshySettings of(ConfigurationSection mob) {
        return new LeshySettings(SETTINGS.whole(mob, "boss.totems.count"), SETTINGS.helper(mob, "boss.totems."),
                SETTINGS.number(mob, "boss.totems.regenPercentPerSecond"), SETTINGS.number(mob, "boss.totems.radius"),
                SETTINGS.number(mob, "boss.snare.seconds"), SETTINGS.number(mob, "boss.crows.seconds"), SETTINGS.number(mob, "boss.blink.seconds"),
                SETTINGS.whole(mob, "boss.wolves.count"), SETTINGS.helper(mob, "boss.wolves."));
    }
}
