package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

/**
 * The trials, the gaze and the penalties of Strix: everything below boss of a mob. A trial that needs a value of
 * its own gets a line in {@link #SETTINGS} and a component in its record.
 */
public record StrixSettings(Trials trials, Dictation dictation, Scales scales, Games games, Gaze gaze, Guardians guardians, Penalties penalties, Finale finale) {

    private static final String BAILIFF = "Strix_Bailiff", FIGURINE = "Strix_Figurine";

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

    /**
     * @param needed        like that of {@link Dictation}, for carrying the weights
     * @param countingTicks more time for a riddle with many weights, because they have to be added up
     */
    public record Scales(double needed, int countingTicks) {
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
     * @param warningTicks   from the tone to the moment that counts
     * @param angle          whoever looks at her head closer than this many degrees is caught
     * @param porcelainTicks how long whoever is caught stands still
     * @param porcelainMore  how much more damage they take in that time, as a share
     * @param damage         what all feathers together take that she throws at whoever is caught, as a share of their health. The
     *                       porcelain multiplies it, and in the finale {@link Finale#damage} as well
     */
    public record Gaze(int everyTicks, int warningTicks, double angle, int porcelainTicks, double porcelainMore, double damage) {
    }

    /**
     * What her porcelain can take, as shares of her own health.
     *
     * @param damage          multiplies the damage of the Bailiff and the Figurine
     * @param gladiatorDamage multiplies the damage of the gladiators, in their duels and in the finale
     * @param bailiffSize     multiplies the size that the Bailiff has in his own file, and so do the others
     */
    public record Guardians(double bailiffHealth, double figurineHealth, double gladiatorHealth, double damage, double gladiatorDamage,
                            double bailiffSize, double figurineSize, double gladiatorSize) {

        /** @param creature the id of one of her porcelain figures */
        public double size(String creature) {
            return switch (creature) {
                case BAILIFF -> bailiffSize;
                case FIGURINE -> figurineSize;
                default -> gladiatorSize;
            };
        }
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

    public static final MobSettings SETTINGS = MobSettings.builder()
            .group("Trials in the library and the court")
            .number("boss.trials.roundDamagePercent", "A solved round costs her (%)", 5, 0, 11, 1,
                    "Share of the health of Strix.")
            .whole("boss.trials.roundsToPass", "Rounds to pass a trial", 2, 1, 3,
                    "Out of three. A passed trial takes one of her attacks in the finale away.")
            .number("boss.trials.failDamagePercent", "A lost round costs the players (%)", 40, 0, 95, 5,
                    "Share of the health of each player it hits. In the library a wave hits everybody, in the court her verdict hits everybody.")
            .group("Library: the Dictation")
            .number("boss.dictation.neededTimePercent", "Time a perfect group needs (%)", 60, 20, 95, 5,
                    "How much of a round is over when a group is done that makes no mistake and never hesitates. The way to the desks decides how long that is. Lower it to give everybody more time.")
            .number("boss.dictation.splashDamagePercent", "Damage at a wrong desk (%)", 30, 0, 95, 5,
                    "Share of the health of each player who stands there when the ink splashes.")
            .number("boss.dictation.dropDamagePercent", "Damage of a drop of ink (%)", 30, 0, 95, 5,
                    "Share of the health of each player it hits. Drops fall from the second round on.")
            .group("Court: the Scales")
            .number("boss.scales.neededTimePercent", "Time to carry the weights (%)", 60, 20, 95, 5,
                    "How much of a round is over when a group is done that knows the solution and never hesitates. The riddle and the way to the weights decide how long that is. Lower it to give everybody more time.")
            .number("boss.scales.manyWeightsSeconds", "More time for many weights (seconds)", 2, 0, 10, 0.5,
                    "On top of the time for the way. Rounds with more than 8 weights get half of it, those with 11 or more all of it. What lies on the pans counts, and what still has to be carried there.")
            .group("Arena: the Games")
            .number("boss.games.seconds", "Time for all duels (seconds)", 130, 10, 300, 5,
                    "The trial is passed if every gladiator is broken by then.")
            .number("boss.games.damagePercent", "All won duels cost her (%)", 15, 0, 33, 1,
                    "Share of the health of Strix. Each won duel costs her an equal part of it.")
            .number("boss.games.healthPerPlayerPercent", "Her extra health per further player (%)", 20, 0, 300, 5,
                    "Use the same value as for the guardians of her dungeon. It does not change her health, it only keeps duels equally long in every group.")
            .group("Her gaze")
            .number("boss.gaze.everySeconds", "Gazes every (seconds)", 25, 8, 120, 1,
                    "Only in the finale. Before that she gazes at fixed moments.")
            .number("boss.gaze.warningSeconds", "Time to look away (seconds)", 0.6, 0.3, 1.6, 0.1,
                    "From the tone to the moment in which whoever looks at her turns to porcelain.")
            .number("boss.gaze.angle", "Catches players who look closer than (degrees)", 55, 10, 120, 5,
                    "Measured from her head. The larger it is, the further players have to turn away.")
            .number("boss.gaze.porcelainSeconds", "Players are porcelain for (seconds)", 3, 0.5, 5, 0.5,
                    "They cannot move in that time.")
            .number("boss.gaze.porcelainDamagePercent", "More damage taken as porcelain (%)", 50, 0, 300, 10,
                    "On top of all damage they take in that time.")
            .number("boss.gaze.damagePercent", "Damage of the feathers after her gaze (%)", 35, 0, 95, 5,
                    "Share of the health of whoever is porcelain that her three feathers take together, wherever they stand. The extra damage as porcelain multiplies it, and in the finale the damage of the finale as well.")
            .group("Porcelain figures", BAILIFF, FIGURINE, "Strix_Murmillo", "Strix_Retiarius")
            .number("boss.guardians.bailiffHealthPercent", "Health of the Bailiff (%)", 50, 0.1, 200, 1,
                    "Share of the health of Strix. He fights after the library and again after the court.")
            .number("boss.guardians.figurineHealthPercent", "Health of the Figurine (%)", 35, 0.1, 200, 1,
                    "Share of the health of Strix. She fights beside the Bailiff after the court.")
            .number("boss.guardians.gladiatorHealthPercent", "Health of a gladiator (%)", 25, 0.1, 200, 1,
                    "Share of the health of Strix against four players. In the duels of a smaller group it is a larger share.")
            .number("boss.guardians.damagePercent", "Damage of the Bailiff and the Figurine (%)", 200, 10, 400, 5,
                    "Multiplies the damage of all of their attacks and of their shards. A single hit never takes more than 90 % of the health of a player.")
            .number("boss.guardians.gladiatorDamagePercent", "Damage of a gladiator (%)", 225, 10, 400, 5,
                    "Multiplies the damage of all attacks of the gladiators, in their duels and in the finale. A single hit never takes more than 90 % of the health of a player.")
            .size("boss.guardians.bailiffSizePercent", "the Bailiff")
            .size("boss.guardians.figurineSizePercent", "the Figurine")
            .size("boss.guardians.gladiatorSizePercent", "a gladiator")
            .group("What a lost trial costs")
            .toggle("boss.penalties.ink", "Library: ink over the eyes", true,
                    "Ink covers part of the screen during the fight against the Bailiff.")
            .toggle("boss.penalties.chains", "Court: in chains", true,
                    "Players can only dodge once before they have to wait, during the fight against the Bailiff and the Figurine.")
            .toggle("boss.penalties.gladiators", "Arena: gladiators stay", true,
                    "Gladiators that still stand fight for her in the finale, with the health they have left.")
            .group("Finale: her own attacks")
            .number("boss.finale.damagePercent", "Damage in the finale (%)", 150, 10, 400, 10,
                    "Multiplies the damage of everything she does herself. A single hit never takes more than 90 % of the health of a player, except for the end of her verdict.")
            .number("boss.finale.rainEverySeconds", "Rain of feathers every (seconds)", 35, 12, 300, 5,
                    "She shoots 20 feathers up, and they fall one after the other where somebody has just stood. Meanwhile she goes on fighting.")
            .number("boss.finale.beamEverySeconds", "Beam from her eyes every (seconds)", 40, 12, 300, 5,
                    "It turns once around her. It never comes together with her gaze.")
            .group("Finale: attacks she keeps after a lost trial")
            .number("boss.finale.nightEverySeconds", "Night falls every (seconds)", 45, 15, 300, 5,
                    "Only if the trial in the library was lost.")
            .number("boss.finale.nightSeconds", "Night lasts (seconds)", 15, 2, 60, 1,
                    "Her attacks are marked later while it is dark, except for the rain of feathers.")
            .number("boss.finale.verdictEverySeconds", "Verdict every (seconds)", 30, 10, 300, 5,
                    "Three blows with her hammer, then the sentence on one player. Only if the trial in the court was lost.")
            .build();

    /** @param mob the configuration of a mob, or null for what is usual */
    public static StrixSettings of(ConfigurationSection mob) {
        return new StrixSettings(
                new Trials(SETTINGS.share(mob, "boss.trials.roundDamagePercent"), SETTINGS.whole(mob, "boss.trials.roundsToPass"), SETTINGS.share(mob, "boss.trials.failDamagePercent")),
                new Dictation(SETTINGS.share(mob, "boss.dictation.neededTimePercent"), SETTINGS.share(mob, "boss.dictation.splashDamagePercent"), SETTINGS.share(mob, "boss.dictation.dropDamagePercent")),
                new Scales(SETTINGS.share(mob, "boss.scales.neededTimePercent"), SETTINGS.ticks(mob, "boss.scales.manyWeightsSeconds")),
                new Games(SETTINGS.ticks(mob, "boss.games.seconds"), SETTINGS.share(mob, "boss.games.damagePercent"), SETTINGS.share(mob, "boss.games.healthPerPlayerPercent")),
                new Gaze(SETTINGS.ticks(mob, "boss.gaze.everySeconds"), SETTINGS.ticks(mob, "boss.gaze.warningSeconds"), SETTINGS.number(mob, "boss.gaze.angle"), SETTINGS.ticks(mob, "boss.gaze.porcelainSeconds"),
                        SETTINGS.share(mob, "boss.gaze.porcelainDamagePercent"), SETTINGS.share(mob, "boss.gaze.damagePercent")),
                new Guardians(SETTINGS.share(mob, "boss.guardians.bailiffHealthPercent"), SETTINGS.share(mob, "boss.guardians.figurineHealthPercent"), SETTINGS.share(mob, "boss.guardians.gladiatorHealthPercent"),
                        SETTINGS.share(mob, "boss.guardians.damagePercent"), SETTINGS.share(mob, "boss.guardians.gladiatorDamagePercent"),
                        SETTINGS.share(mob, "boss.guardians.bailiffSizePercent"), SETTINGS.share(mob, "boss.guardians.figurineSizePercent"), SETTINGS.share(mob, "boss.guardians.gladiatorSizePercent")),
                new Penalties(SETTINGS.isOn(mob, "boss.penalties.ink"), SETTINGS.isOn(mob, "boss.penalties.chains"), SETTINGS.isOn(mob, "boss.penalties.gladiators")),
                new Finale(SETTINGS.share(mob, "boss.finale.damagePercent"), SETTINGS.ticks(mob, "boss.finale.rainEverySeconds"), SETTINGS.ticks(mob, "boss.finale.beamEverySeconds"),
                        SETTINGS.ticks(mob, "boss.finale.nightEverySeconds"), SETTINGS.ticks(mob, "boss.finale.nightSeconds"), SETTINGS.ticks(mob, "boss.finale.verdictEverySeconds")));
    }
}
