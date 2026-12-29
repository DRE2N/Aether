package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The spells of the bosses below the cathedral of Rotterswall: boss.dome, boss.knights, boss.chains and boss.bond of a mob,
 * shared with Hermes. All shares are from 0 to 1.
 *
 * @param reflectMost   the most that one projectile takes when the dome throws it back, as a share of the health of a player
 * @param knightHealth  what a knight can take, as a share of the health of the boss
 * @param chainShare    how much of the damage to one player the others take as well
 * @param bondShare     how much of the damage to the boss the player at the other end takes
 * @param bondMost      the most that takes them in a second, as a share of their health
 */
public record CryptSettings(int domeTicks, double reflectMost, int knights, double knightHealth, int chainTicks, double chainShare,
                            int bondTicks, double bondShare, double bondMost) {

    private record Range(double usual, double min, double max, boolean whole) {
    }

    private static final Map<String, Range> RANGES = new LinkedHashMap<>();

    static {
        RANGES.put("boss.dome.seconds", new Range(8, 1, 60, false));
        RANGES.put("boss.dome.reflectMostPercent", new Range(25, 1, 100, false));
        RANGES.put("boss.knights.count", new Range(8, 1, 12, true));
        RANGES.put("boss.knights.healthPercent", new Range(0.7, 0.01, 20, false));
        RANGES.put("boss.chains.seconds", new Range(10, 1, 60, false));
        RANGES.put("boss.chains.sharePercent", new Range(50, 0, 100, false));
        RANGES.put("boss.bond.seconds", new Range(12, 1, 60, false));
        RANGES.put("boss.bond.sharePercent", new Range(100, 0, 100, false));
        RANGES.put("boss.bond.mostPerSecondPercent", new Range(15, 1, 100, false));
    }

    /** @param mob the configuration of a mob, or null for what is usual */
    public static CryptSettings of(ConfigurationSection mob) {
        return new CryptSettings(ticks(mob, "boss.dome.seconds"), value(mob, "boss.dome.reflectMostPercent") / 100,
                (int) value(mob, "boss.knights.count"), value(mob, "boss.knights.healthPercent") / 100,
                ticks(mob, "boss.chains.seconds"), value(mob, "boss.chains.sharePercent") / 100,
                ticks(mob, "boss.bond.seconds"), value(mob, "boss.bond.sharePercent") / 100, value(mob, "boss.bond.mostPerSecondPercent") / 100);
    }

    private static int ticks(ConfigurationSection mob, String path) {
        return (int) Math.round(value(mob, path) * 20);
    }

    private static double value(ConfigurationSection mob, String path) {
        Range range = RANGES.get(path);
        return mob == null ? range.usual : Math.clamp(mob.getDouble(path, range.usual), range.min, range.max);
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
        return errors;
    }

    private static String text(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }
}
