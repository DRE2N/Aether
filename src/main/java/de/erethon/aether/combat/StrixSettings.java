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
    }

    public static final MobSettings SETTINGS = MobSettings.builder()
            .multiplier()
            .multiplier("boss.finale.damagePercent", "Damage in the finale (%)", "Multiplies the damage of everything she does herself in the finale.")
            .multiplier("boss.guardians.damagePercent", "Damage of the Bailiff and the Figurine (%)", "Multiplies the damage of all of their attacks and of their shards. What each attack takes is in their own files.")
            .multiplier("boss.guardians.gladiatorDamagePercent", "Damage of a gladiator (%)", "Multiplies the damage of all attacks of the gladiators, in their duels and in the finale. What each attack takes is in their own files.")
            .attacks("Finale: damage of her attacks")
            .attack("sweep", "Sweep", 85, 34, "In front of her.")
            .attack("peck", "Peck", 65, 18, "A short line.")
            .attack("peck2", "Second peck", 65, 14, "Right after the first one.")
            .attack("pounce", "Pounce", 95, 28, "A circle that follows somebody and then stays.")
            .attack("lookback", "Look back", 65, 16, "Behind her.")
            .attack("whirl", "Whirl", 85, 24, "First close around her, a second later farther out.")
            .attack("landing", "Landing", 45, 16, "In the middle, when she comes down.")
            .attack("fan", "Fan of feathers", 65, 28, "Three lines in front of her.")
            .attack("rain", "Feather of the rain", 50, 26, "20 of them where somebody has just stood. Two can hit the same player within a second.")
            .attack("beam", "Beam from her eyes", 75, 20, "It turns once around her.")
            .attack("dive", "Dive", 110, 32, "A wide way through the whole arena.")
            .attack("ring", "Rings of the verdict", 80, 26, "They spread from her hammer. A jump helps.")
            .group("Trials in the library and the court")
            .number("boss.trials.roundDamagePercent", "A solved round costs her (%)", 5, 0, 11, 1,
                    "Share of the health of Strix.")
            .whole("boss.trials.roundsToPass", "Rounds to pass a trial", 2, 1, 3,
                    "Out of three. A passed trial takes one of her attacks in the finale away.")
            .number("boss.trials.failDamagePercent", "A lost round costs the players (%)", 70, 0, 500, 5,
                    "Share of the full health of each player it hits, before armor. In the library a wave hits everybody, in the court her verdict hits everybody.")
            .group("Library: the Dictation")
            .number("boss.dictation.neededTimePercent", "Time a perfect group needs (%)", 60, 20, 95, 5,
                    "How much of a round is over when a group is done that makes no mistake and never hesitates. The way to the desks decides how long that is. Lower it to give everybody more time.")
            .number("boss.dictation.splashDamagePercent", "Damage at a wrong desk (%)", 60, 0, 500, 5,
                    "Share of the full health, before armor, of each player who stands there when the ink splashes.")
            .number("boss.dictation.dropDamagePercent", "Damage of a drop of ink (%)", 50, 0, 500, 5,
                    "Share of the full health, before armor, of each player it hits. Drops fall from the second round on.")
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
            .number("boss.games.healthPerPlayerPercent", "Her extra health per further player (%)", 80, 0, 300, 5,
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
            .number("boss.gaze.damagePercent", "Damage of the feathers after her gaze (%)", 50, 0, 500, 5,
                    "Share of the full health of whoever is porcelain that her three feathers take together before armor, wherever they stand. The extra damage as porcelain multiplies it, and in the finale the damage of the finale as well.")
            .group("Porcelain figures", BAILIFF, FIGURINE, "Strix_Murmillo", "Strix_Retiarius")
            .number("boss.guardians.bailiffHealthPercent", "Health of the Bailiff (%)", 24, 0.1, 200, 1,
                    "Share of the health of Strix. He fights after the library and again after the court.")
            .number("boss.guardians.figurineHealthPercent", "Health of the Figurine (%)", 18, 0.1, 200, 1,
                    "Share of the health of Strix. She fights beside the Bailiff after the court.")
            .number("boss.guardians.gladiatorHealthPercent", "Health of a gladiator (%)", 8, 0.1, 200, 1,
                    "Share of the health of Strix against four players. In the duels of a smaller group it is a larger share.")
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
            .group("Finale: how often she attacks")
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

    /** What her porcelain figures have in their own files. */
    public static final MobSettings BAILIFF_ATTACKS = MobSettings.builder().attacks()
            .attack("fist", "Fist", 85, 28, "A circle in front of him.")
            .attack("charge", "Charge", 90, 24, "He runs over whoever is in his way.")
            .attack("backhand", "Backhand", 75, 22, "All around him except behind his back.")
            .attack("burst", "Burst of shards", 70, 20, "Where he has lost a piece.")
            .build();
    public static final MobSettings FIGURINE_ATTACKS = MobSettings.builder().attacks()
            .attack("fan", "Shard", 75, 28, "Thrown in a line.")
            .attack("spin", "Spin", 80, 28, "All around her.")
            .attack("burst", "Burst of shards", 70, 20, "Where she has lost a piece.")
            .build();
    public static final MobSettings MURMILLO_ATTACKS = MobSettings.builder().attacks()
            .attack("bash", "Shield bash", 65, 22, "Throws back.")
            .attack("thrust", "Thrust", 60, 16, "A short line.")
            .attack("slash", "Slash", 80, 28, "In front of him.")
            .attack("rush", "Rush", 85, 34, "Behind his shield.")
            .attack("guard", "Blow out of his guard", 95, 68, "Whoever strikes his shield gets it.")
            .build();
    public static final MobSettings RETIARIUS_ATTACKS = MobSettings.builder().attacks()
            .attack("thrust", "Long thrust", 80, 28, "A long line.")
            .attack("net", "Net", 30, 36, "It also holds whoever it catches.")
            .attack("sweep", "Sweep", 75, 24, "In front of him.")
            .attack("hurl", "Thrown trident", 85, 26, "A long line.")
            .attack("whirl", "Whirl", 80, 30, "Around him, but not close to him.")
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
