package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The jumps, the brood, the poison and the webs of the Broodmother: boss.jump, boss.brood, boss.poison and boss.web of a mob, shared with Hermes.
 *
 * @param jumpTicks       between two jumps on average, besides those that depend on her health
 * @param eggHealth       what an egg can take, as a share of the health of the boss
 * @param hatchlingHealth the same for a small spider
 * @param hatchlings      small spiders in one egg
 * @param atMost          small spiders at the same time. Eggs that would exceed it wait.
 */
public record BroodSettings(int jumpTicks, int clutchTicks, int ripenTicks, double eggHealth, double hatchlingHealth, int hatchlings, int atMost, int poisonTicks, int webTicks, Opacity opacity) {

    /** How much a web in the face hides. */
    public enum Opacity {
        LIGHT, NORMAL, DENSE;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private record Range(double usual, double min, double max, boolean whole) {
    }

    public static final String OPACITY = "boss.web.opacity";
    private static final Map<String, Range> RANGES = new LinkedHashMap<>();

    static {
        RANGES.put("boss.jump.everySeconds", new Range(20, 5, 300, false));
        RANGES.put("boss.brood.clutchSeconds", new Range(7, 2, 300, false));
        RANGES.put("boss.brood.ripenSeconds", new Range(14, 3, 120, false));
        RANGES.put("boss.brood.eggHealthPercent", new Range(1, 0.01, 20, false));
        RANGES.put("boss.brood.hatchlingHealthPercent", new Range(0.4, 0.01, 20, false));
        RANGES.put("boss.brood.hatchlings", new Range(3, 1, 6, true));
        RANGES.put("boss.brood.atMost", new Range(9, 1, 20, true));
        RANGES.put("boss.poison.seconds", new Range(6, 1, 30, false));
        RANGES.put("boss.web.seconds", new Range(5, 1, 20, false));
    }

    /** @param mob the configuration of a mob, or null for what is usual */
    public static BroodSettings of(ConfigurationSection mob) {
        return new BroodSettings(ticks(mob, "boss.jump.everySeconds"), ticks(mob, "boss.brood.clutchSeconds"), ticks(mob, "boss.brood.ripenSeconds"), value(mob, "boss.brood.eggHealthPercent") / 100,
                value(mob, "boss.brood.hatchlingHealthPercent") / 100, (int) value(mob, "boss.brood.hatchlings"), (int) value(mob, "boss.brood.atMost"),
                ticks(mob, "boss.poison.seconds"), ticks(mob, "boss.web.seconds"), opacity(mob));
    }

    private static int ticks(ConfigurationSection mob, String path) {
        return (int) Math.round(value(mob, path) * 20);
    }

    private static double value(ConfigurationSection mob, String path) {
        Range range = RANGES.get(path);
        return mob == null ? range.usual : Math.clamp(mob.getDouble(path, range.usual), range.min, range.max);
    }

    private static Opacity opacity(ConfigurationSection mob) {
        String name = mob == null ? null : mob.getString(OPACITY);
        return Arrays.stream(Opacity.values()).filter(value -> value.id().equalsIgnoreCase(name)).findFirst().orElse(Opacity.NORMAL);
    }

    public static List<String> validate(ConfigurationSection mob) {
        List<String> errors = new ArrayList<>();
        RANGES.forEach((path, range) -> {
            if (!mob.contains(path)) return;
            if (!(mob.get(path) instanceof Number number) || range.whole && number.doubleValue() != Math.rint(number.doubleValue())) {
                errors.add(path + " must be " + (range.whole ? "a whole number." : "a number."));
            } else if (number.doubleValue() < range.min || number.doubleValue() > range.max) {
                errors.add(path + " must be between " + text(range.min) + " and " + text(range.max) + ".");
            }
        });
        if (mob.contains(OPACITY) && Arrays.stream(Opacity.values()).noneMatch(value -> value.id().equalsIgnoreCase(mob.getString(OPACITY)))) {
            errors.add(OPACITY + " must be one of " + Arrays.stream(Opacity.values()).map(Opacity::id).collect(Collectors.joining(", ")) + ".");
        }
        return errors;
    }

    private static String text(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }
}
