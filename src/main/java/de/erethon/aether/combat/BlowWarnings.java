package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Which blows of a boss are marked on the ground before they land: boss.blowWarnings of a mob, shared with Hermes. */
public enum BlowWarnings {

    /** Players have to read them from its body. */
    NONE,
    /** Only those that it charges up and that hurt most. */
    CHARGED,
    ALL;

    public static final String PATH = "boss.blowWarnings";

    /** @param mob the configuration of a mob, or null */
    public static BlowWarnings of(ConfigurationSection mob) {
        String name = mob == null ? null : mob.getString(PATH);
        for (BlowWarnings value : values()) if (value.id().equalsIgnoreCase(name)) return value;
        return NONE;
    }

    public static List<String> validate(ConfigurationSection mob) {
        if (!mob.contains(PATH)) return List.of();
        String name = mob.getString(PATH);
        if (Arrays.stream(values()).anyMatch(value -> value.id().equalsIgnoreCase(name))) return List.of();
        return List.of(PATH + " must be one of " + Arrays.stream(values()).map(BlowWarnings::id).collect(Collectors.joining(", ")) + ".");
    }

    private String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
