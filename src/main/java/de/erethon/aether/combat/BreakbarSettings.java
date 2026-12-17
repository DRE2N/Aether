package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Validation for a mob's boss.breakbar section, shared with Hermes. */
public final class BreakbarSettings {

    public static final double DEFAULT_CC_PRESSURE_PER_SECOND = 20.0;
    /** Stun and fear count fully; softer control counts for this share of its duration. */
    public static final double SOFT_CC_WEIGHT = 0.5;

    private record Range(double min, double max, boolean whole) {}

    private static final Map<String, Range> RANGES = Map.of(
            "max", new Range(1, 10000, false),
            "windowTicks", new Range(20, 1200, true),
            "intervalTicks", new Range(40, 12000, true),
            "brokenTicks", new Range(20, 600, true),
            "damageMultiplier", new Range(1, 5, false),
            "viewRadius", new Range(8, 128, false),
            "ccPressurePerSecond", new Range(0, 1000, false));

    private BreakbarSettings() {
    }

    public static List<String> validate(ConfigurationSection breakbar) {
        List<String> errors = new ArrayList<>();
        if (breakbar == null) {
            return errors;
        }
        for (String flag : List.of("enabled", "autoWindow")) {
            if (breakbar.contains(flag) && !breakbar.isBoolean(flag)) {
                errors.add("boss.breakbar." + flag + " must be true or false.");
            }
        }
        RANGES.forEach((key, range) -> {
            if (!breakbar.contains(key)) {
                return;
            }
            Object raw = breakbar.get(key);
            if (!(raw instanceof Number number) || (range.whole() && number.doubleValue() != Math.rint(number.doubleValue()))) {
                errors.add("boss.breakbar." + key + " must be " + (range.whole() ? "a whole number." : "a number."));
                return;
            }
            if (number.doubleValue() < range.min() || number.doubleValue() > range.max()) {
                errors.add("boss.breakbar." + key + " must be between " + fmt(range.min()) + " and " + fmt(range.max()) + ".");
            }
        });
        int window = breakbar.getInt("windowTicks", 140);
        if (breakbar.contains("intervalTicks") && breakbar.getInt("intervalTicks") < window + 20) {
            errors.add("boss.breakbar.intervalTicks must be at least windowTicks + 20.");
        }
        return errors;
    }

    private static String fmt(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }
}
