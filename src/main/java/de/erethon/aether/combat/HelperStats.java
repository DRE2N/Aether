package de.erethon.aether.combat;

/**
 * What a boss makes of a creature that it calls, such as an egg or a knight. See {@link MobSettings.Builder#helper}.
 *
 * @param health what it can take, as a share of the health of the boss
 * @param damage what its blow takes, as a share of the full health of a player before armor
 * @param size   multiplies the size that it has in its own file
 */
public record HelperStats(double health, double damage, double size) {
}
