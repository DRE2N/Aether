package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The trials, the gaze and the penalties of Strix: everything below boss of a mob, shared with Hermes. A trial that needs
 * a value of its own gets a line in {@link #RANGES} and a component in its record.
 */
public record StrixSettings(Trials trials, Dictation dictation, Scales scales, Games games, Gaze gaze, Guardians guardians, Penalties penalties, Finale finale) {

    /**
     * What all trials have in common.
     *
     * @param roundDamage what a solved round costs her, as a share of her health
     * @param toPass      solved rounds that pass a trial
     * @param failDamage  what a failed round costs every player, as a share of their health
     */
    public record Trials(double roundDamage, int toPass, double failDamage) {
    }

    /**
     * @param needed       how much of the time a group needs that makes no mistake and never hesitates, as a share. The way to
     *                     the desks decides how long that is
     * @param splashDamage what a wrong desk costs whoever stands there, as a share of their health
     * @param dropDamage   what a drop of ink costs from the second round on, as a share of the health of a player
     */
    public record Dictation(double needed, double splashDamage, double dropDamage) {
    }

    /** @param needed like that of {@link Dictation}, for carrying the weights */
    public record Scales(double needed) {
    }

    /**
     * @param ticks     time for all duels together
     * @param damage    what all duels cost her together if they are won, as a share of her health
     * @param perPlayer how much health every further player gives her in the dungeon, as a share of what she has against one.
     *                  A gladiator gets a larger share of it in a small group, so that he always takes as long.
     */
    public record Games(int ticks, double damage, double perPlayer) {
    }

    /**
     * @param everyTicks     from one gaze to the next while she fights herself
     * @param angle          whoever looks at her head closer than this many degrees is caught
     * @param porcelainTicks how long whoever is caught stands still
     * @param porcelainMore  how much more damage they take in that time, as a share
     * @param damage         what it costs in the finale before {@link Finale#damage}, as a share of the health of a player
     */
    public record Gaze(int everyTicks, double angle, int porcelainTicks, double porcelainMore, double damage) {
    }

    /**
     * What her porcelain can take, as shares of her own health.
     *
     * @param gladiatorDamage multiplies the damage of the gladiators, in their duels and in the finale
     */
    public record Guardians(double bailiffHealth, double figurineHealth, double gladiatorHealth, double gladiatorDamage) {
    }

    /** What a lost trial costs in the next part of the fight. */
    public record Penalties(boolean ink, boolean chains, boolean gladiators) {
    }

    /**
     * How she fights herself. Night and verdict only come if their trial was lost.
     *
     * @param damage multiplies the damage of everything that she does herself in the finale
     */
    public record Finale(double damage, int rainEveryTicks, int beamEveryTicks, int nightEveryTicks, int nightTicks, int verdictEveryTicks) {

        /** Nobody at full health falls to a single hit, however high the damage is set. */
        public static final double MOST = 0.9;
        /** From there on a hit is meant to kill. */
        private static final double DEADLY = 1;

        /**
         * What a hit of hers takes in the finale, as a share of the health of a player.
         *
         * @param share  what the attack is made for
         * @param factor what the damage is multiplied with after that, for example by a dungeon
         */
        public double hit(double share, double factor) {
            return share >= DEADLY || factor <= 0 ? share : Math.min(MOST / factor, share * damage);
        }
    }

    private record Range(double usual, double min, double max, boolean whole) {
    }

    private static final Map<String, Range> RANGES = new LinkedHashMap<>();
    /** Everything that is on unless somebody turns it off. */
    private static final List<String> SWITCHES = List.of("boss.penalties.ink", "boss.penalties.chains", "boss.penalties.gladiators");

    static {
        RANGES.put("boss.trials.roundDamagePercent", new Range(5, 0, 11, false));
        RANGES.put("boss.trials.roundsToPass", new Range(2, 1, 3, true));
        RANGES.put("boss.trials.failDamagePercent", new Range(40, 0, 95, false));
        RANGES.put("boss.dictation.neededTimePercent", new Range(60, 20, 95, false));
        RANGES.put("boss.dictation.splashDamagePercent", new Range(30, 0, 95, false));
        RANGES.put("boss.dictation.dropDamagePercent", new Range(30, 0, 95, false));
        RANGES.put("boss.scales.neededTimePercent", new Range(60, 20, 95, false));
        RANGES.put("boss.games.seconds", new Range(100, 10, 300, false));
        RANGES.put("boss.games.damagePercent", new Range(15, 0, 33, false));
        RANGES.put("boss.games.healthPerPlayerPercent", new Range(20, 0, 300, false));
        RANGES.put("boss.gaze.everySeconds", new Range(25, 8, 120, false));
        RANGES.put("boss.gaze.angle", new Range(55, 10, 120, false));
        RANGES.put("boss.gaze.porcelainSeconds", new Range(3, 0.5, 5, false));
        RANGES.put("boss.gaze.porcelainDamagePercent", new Range(50, 0, 300, false));
        RANGES.put("boss.gaze.damagePercent", new Range(30, 0, 95, false));
        RANGES.put("boss.guardians.bailiffHealthPercent", new Range(35, 0.1, 200, false));
        RANGES.put("boss.guardians.figurineHealthPercent", new Range(25, 0.1, 200, false));
        RANGES.put("boss.guardians.gladiatorHealthPercent", new Range(16, 0.1, 200, false));
        RANGES.put("boss.guardians.gladiatorDamagePercent", new Range(150, 10, 400, false));
        RANGES.put("boss.finale.damagePercent", new Range(150, 10, 400, false));
        RANGES.put("boss.finale.rainEverySeconds", new Range(35, 12, 300, false));
        RANGES.put("boss.finale.beamEverySeconds", new Range(40, 12, 300, false));
        RANGES.put("boss.finale.nightEverySeconds", new Range(45, 15, 300, false));
        RANGES.put("boss.finale.nightSeconds", new Range(10, 2, 60, false));
        RANGES.put("boss.finale.verdictEverySeconds", new Range(30, 10, 300, false));
    }

    /** @param mob the configuration of a mob, or null for what is usual */
    public static StrixSettings of(ConfigurationSection mob) {
        return new StrixSettings(
                new Trials(share(mob, "boss.trials.roundDamagePercent"), (int) value(mob, "boss.trials.roundsToPass"), share(mob, "boss.trials.failDamagePercent")),
                new Dictation(share(mob, "boss.dictation.neededTimePercent"), share(mob, "boss.dictation.splashDamagePercent"), share(mob, "boss.dictation.dropDamagePercent")),
                new Scales(share(mob, "boss.scales.neededTimePercent")),
                new Games(ticks(mob, "boss.games.seconds"), share(mob, "boss.games.damagePercent"), share(mob, "boss.games.healthPerPlayerPercent")),
                new Gaze(ticks(mob, "boss.gaze.everySeconds"), value(mob, "boss.gaze.angle"), ticks(mob, "boss.gaze.porcelainSeconds"),
                        share(mob, "boss.gaze.porcelainDamagePercent"), share(mob, "boss.gaze.damagePercent")),
                new Guardians(share(mob, "boss.guardians.bailiffHealthPercent"), share(mob, "boss.guardians.figurineHealthPercent"), share(mob, "boss.guardians.gladiatorHealthPercent"),
                        share(mob, "boss.guardians.gladiatorDamagePercent")),
                new Penalties(isOn(mob, "boss.penalties.ink"), isOn(mob, "boss.penalties.chains"), isOn(mob, "boss.penalties.gladiators")),
                new Finale(share(mob, "boss.finale.damagePercent"), ticks(mob, "boss.finale.rainEverySeconds"), ticks(mob, "boss.finale.beamEverySeconds"),
                        ticks(mob, "boss.finale.nightEverySeconds"), ticks(mob, "boss.finale.nightSeconds"), ticks(mob, "boss.finale.verdictEverySeconds")));
    }

    private static int ticks(ConfigurationSection mob, String path) {
        return (int) Math.round(value(mob, path) * 20);
    }

    private static double share(ConfigurationSection mob, String path) {
        return value(mob, path) / 100;
    }

    private static double value(ConfigurationSection mob, String path) {
        Range range = RANGES.get(path);
        return mob == null ? range.usual : Math.clamp(mob.getDouble(path, range.usual), range.min, range.max);
    }

    private static boolean isOn(ConfigurationSection mob, String path) {
        return mob == null || mob.getBoolean(path, true);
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
        for (String path : SWITCHES) if (mob.contains(path) && !(mob.get(path) instanceof Boolean)) errors.add(path + " must be true or false.");
        return errors;
    }

    private static String text(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }
}
