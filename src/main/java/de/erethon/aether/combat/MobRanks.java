package de.erethon.aether.combat;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.Attribute;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mob ranks scale the level curve per attribute, so trash dies fast and veterans last.
 * A mob picks its rank with {@code rank:}; mobs without one use {@code defaultRank}.
 */
public record MobRanks(String defaultRank, Map<String, Map<Holder<Attribute>, Double>> ranks) {

    public static final MobRanks NONE = new MobRanks("", Map.of());
    private static final double MAX_MULTIPLIER = 100.0;

    public double multiplier(String rank, Holder<Attribute> attribute) {
        String key = rank == null || rank.isBlank() ? defaultRank : rank.toLowerCase(Locale.ROOT);
        Map<Holder<Attribute>, Double> values = ranks.get(key);
        return values == null ? 1.0 : values.getOrDefault(attribute, 1.0);
    }

    public boolean hasRank(String rank) {
        return rank != null && ranks.containsKey(rank.toLowerCase(Locale.ROOT));
    }

    public static MobRanks load(ConfigurationSection config) {
        List<String> problems = validate(config);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join(" ", problems));
        }
        ConfigurationSection section = config.getConfigurationSection("ranks");
        if (section == null) {
            return NONE;
        }
        Map<String, Map<Holder<Attribute>, Double>> loaded = new HashMap<>();
        for (String rank : section.getKeys(false)) {
            ConfigurationSection values = section.getConfigurationSection(rank);
            Map<Holder<Attribute>, Double> multipliers = new HashMap<>();
            for (String name : values.getKeys(false)) {
                multipliers.put(attribute(name), values.getDouble(name));
            }
            loaded.put(rank.toLowerCase(Locale.ROOT), Map.copyOf(multipliers));
        }
        return new MobRanks(config.getString("defaultRank", "").toLowerCase(Locale.ROOT), Map.copyOf(loaded));
    }

    /** Checks curves and ranks of a mob-attribute-curves file. */
    public static List<String> validate(ConfigurationSection config) {
        List<String> problems = new ArrayList<>();
        try {
            MobAttributeCurve.load(config);
        } catch (IllegalArgumentException e) {
            problems.add(e.getMessage() + ".");
        }
        ConfigurationSection section = config.getConfigurationSection("ranks");
        if (section == null) {
            if (config.contains("defaultRank")) {
                problems.add("defaultRank is set but there is no ranks section.");
            }
            return problems;
        }
        for (String rank : section.getKeys(false)) {
            if (!rank.matches("[a-z0-9_]+")) {
                problems.add("Rank '" + rank + "' must use lowercase letters, digits, or underscores.");
            }
            ConfigurationSection values = section.getConfigurationSection(rank);
            if (values == null) {
                problems.add("Rank '" + rank + "' must map attributes to multipliers.");
                continue;
            }
            for (String name : values.getKeys(false)) {
                if (attribute(name) == null) {
                    problems.add("Rank '" + rank + "' uses unknown attribute '" + name + "'.");
                }
                Object raw = values.get(name);
                if (!(raw instanceof Number number) || number.doubleValue() <= 0 || number.doubleValue() > MAX_MULTIPLIER) {
                    problems.add("Rank '" + rank + "' multiplier for " + name + " must be a number above 0 and at most 100.");
                }
            }
        }
        String defaultRank = config.getString("defaultRank", "");
        if (!defaultRank.isBlank() && !section.contains(defaultRank)) {
            problems.add("defaultRank '" + defaultRank + "' is not a defined rank.");
        }
        return problems;
    }

    private static Holder<Attribute> attribute(String name) {
        Identifier id = Identifier.tryParse(name);
        return id == null ? null : BuiltInRegistries.ATTRIBUTE.get(id).orElse(null);
    }
}
