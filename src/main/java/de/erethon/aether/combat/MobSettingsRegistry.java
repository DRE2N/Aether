package de.erethon.aether.combat;

import de.erethon.aether.creature.AetherBaseMob;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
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

    /** The settings of this class, which has to be registered. */
    public static @NotNull MobSettings of(@NotNull Class<? extends AetherBaseMob> mob) {
        MobSettings settings = SETTINGS.get(mob.getName());
        if (settings == null) throw new IllegalStateException(mob.getSimpleName() + " has no settings. Register them in Aether.");
        return settings;
    }

    /** What is wrong with the settings that the class of this mob has. */
    public static @NotNull List<String> validate(@NotNull ConfigurationSection mob) {
        MobSettings settings = SETTINGS.get(mob.getString("class", ""));
        return settings == null ? List.of() : settings.validate(mob);
    }

    /**
     * What is wrong with settings that somebody else has for a mob, such as a dungeon, see {@link de.erethon.aether.creature.NPCData#with}.
     *
     * @param mob       the name of its class
     * @param overrides values by their path in the file of the mob
     */
    public static @NotNull List<String> validateOverrides(@NotNull String mob, @NotNull Map<String, ?> overrides) {
        MobSettings settings = SETTINGS.get(mob);
        List<String> problems = new ArrayList<>();
        ConfigurationSection values = new MemoryConfiguration();
        overrides.forEach((path, value) -> {
            if (settings == null || !settings.has(path)) problems.add("There is no setting " + path + ".");
            else values.set(path, value);
        });
        if (settings != null) problems.addAll(settings.validate(values));
        return problems;
    }
}
