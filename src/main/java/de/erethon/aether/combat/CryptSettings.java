package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;

/**
 * The spells of the bosses below the cathedral of Rotterswall: boss.dome, boss.knights, boss.chains and boss.bond of a mob.
 * All shares are from 0 to 1.
 *
 * @param reflectMost   the most that one projectile takes when the dome throws it back, as a share of the health of a player
 * @param knightHealth  what a knight can take, as a share of the health of the boss
 * @param chainShare    how much of the damage to one player the others take as well
 * @param bondShare     how much of the damage to the boss the player at the other end takes
 * @param bondMost      the most that takes them in a second, as a share of their health
 */
public record CryptSettings(int domeTicks, double reflectMost, int knights, double knightHealth, int chainTicks, double chainShare,
                            int bondTicks, double bondShare, double bondMost) {

    public static final MobSettings ZAMUEL = MobSettings.builder()
            .group("Reflecting dome")
            .number("boss.dome.seconds", "Dome stands for (seconds)", 8, 1, 60, 1, "It throws back what is shot into it from outside.")
            .number("boss.dome.reflectMostPercent", "Most a thrown back shot takes (%)", 25, 1, 100, 1, "Share of the health of the player it hits.")
            .build();

    public static final MobSettings ALGATUS = MobSettings.builder()
            .group("Knights, chains and soul bond")
            .whole("boss.knights.count", "Knights that rise", 8, 1, 12, "No more than these stand at once.")
            .number("boss.knights.healthPercent", "Health of a knight (%)", 0.7, 0.01, 20, 0.1, "Share of the health of Algatus.")
            .number("boss.chains.seconds", "Chains last (seconds)", 10, 1, 60, 1, "They tie every player to him.")
            .number("boss.chains.sharePercent", "Damage passed on by chains (%)", 50, 0, 100, 5, "What the other chained players take of the damage to one.")
            .number("boss.bond.seconds", "Soul bond lasts (seconds)", 12, 1, 60, 1, "It ties one player to Skarul.")
            .number("boss.bond.sharePercent", "Damage passed on by the bond (%)", 100, 0, 100, 5, "What the bound player takes of the damage to Skarul.")
            .number("boss.bond.mostPerSecondPercent", "Most the bond takes in a second (%)", 15, 1, 100, 1, "Share of the health of the bound player.")
            .build();

    /** @param mob the configuration of a mob, or null for what is usual */
    public static CryptSettings of(ConfigurationSection mob) {
        return new CryptSettings(ZAMUEL.ticks(mob, "boss.dome.seconds"), ZAMUEL.share(mob, "boss.dome.reflectMostPercent"),
                ALGATUS.whole(mob, "boss.knights.count"), ALGATUS.share(mob, "boss.knights.healthPercent"),
                ALGATUS.ticks(mob, "boss.chains.seconds"), ALGATUS.share(mob, "boss.chains.sharePercent"),
                ALGATUS.ticks(mob, "boss.bond.seconds"), ALGATUS.share(mob, "boss.bond.sharePercent"), ALGATUS.share(mob, "boss.bond.mostPerSecondPercent"));
    }
}
