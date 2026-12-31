package de.erethon.aether.combat;

import de.erethon.aether.creature.AetherBaseMob;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Which classes of mobs have {@link MobSettings} of their own. Hermes reads it, also from other threads. */
public final class MobSettingsRegistry {

    private static final Map<String, MobSettings> SETTINGS = new ConcurrentHashMap<>();

    private MobSettingsRegistry() {
    }

    /** Settings that this class already had are replaced. */
    public static void register(@NotNull Class<? extends AetherBaseMob> mob, @NotNull MobSettings settings) {
        SETTINGS.put(mob.getName(), settings);
    }

    /** The settings by the name of the class, as it is in the file of a mob. */
    public static @NotNull Map<String, MobSettings> all() {
        return Map.copyOf(SETTINGS);
    }

    /** What is wrong with the settings that the class of this mob has. */
    public static @NotNull List<String> validate(@NotNull ConfigurationSection mob) {
        MobSettings settings = SETTINGS.get(mob.getString("class", ""));
        return settings == null ? List.of() : settings.validate(mob);
    }
}
