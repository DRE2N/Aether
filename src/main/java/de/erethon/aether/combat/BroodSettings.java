package de.erethon.aether.combat;

import de.erethon.aether.combat.MobSettings.Choice;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;

/**
 * The jumps, the brood, the poison and the webs of the Broodmother: boss.jump, boss.brood, boss.poison and boss.web of a mob.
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

    public static final MobSettings SETTINGS = MobSettings.builder()
            .group("Jumps, eggs, poison and webs")
            .number("boss.jump.everySeconds", "Jumps on a player every (seconds)", 20, 5, 300, 1,
                    "On average. The real time is up to 40 % shorter or longer. Her jumps at certain shares of her health come on top.")
            .number("boss.brood.clutchSeconds", "New egg every (seconds)", 7, 2, 300, 1, "Two at once from half of her health on. Up to twelve eggs lie in the nest.")
            .number("boss.brood.ripenSeconds", "Eggs hatch after (seconds)", 14, 3, 120, 1, "Players hear knocking for the last four seconds.")
            .number("boss.brood.eggHealthPercent", "Health of an egg (%)", 1, 0.01, 20, 0.1, "Share of the health of the Broodmother.")
            .whole("boss.brood.hatchlings", "Spiderlings in an egg", 3, 1, 6, "How many come out of each egg.")
            .number("boss.brood.hatchlingHealthPercent", "Health of a spiderling (%)", 0.4, 0.01, 20, 0.05, "Share of the health of the Broodmother.")
            .whole("boss.brood.atMost", "Spiderlings at once", 9, 1, 20, "Eggs that would exceed it wait.")
            .number("boss.poison.seconds", "Poison lasts (seconds)", 6, 1, 30, 1, "Each stack takes 1 % of the full health per second. There are at most five.")
            .number("boss.web.seconds", "Web in the face lasts (seconds)", 5, 1, 20, 1, "It slows down as well. A dodge tears it off.")
            .choice("boss.web.opacity", "How much a web in the face hides", Opacity.NORMAL.id(),
                    "It always stays thinner in the middle, so that players can still see marks on the ground.",
                    new Choice(Opacity.LIGHT.id(), "Light"), new Choice(Opacity.NORMAL.id(), "Normal"), new Choice(Opacity.DENSE.id(), "Dense"))
            .build();

    /** @param mob the configuration of a mob, or null for what is usual */
    public static BroodSettings of(ConfigurationSection mob) {
        return new BroodSettings(SETTINGS.ticks(mob, "boss.jump.everySeconds"), SETTINGS.ticks(mob, "boss.brood.clutchSeconds"), SETTINGS.ticks(mob, "boss.brood.ripenSeconds"),
                SETTINGS.share(mob, "boss.brood.eggHealthPercent"), SETTINGS.share(mob, "boss.brood.hatchlingHealthPercent"),
                SETTINGS.whole(mob, "boss.brood.hatchlings"), SETTINGS.whole(mob, "boss.brood.atMost"),
                SETTINGS.ticks(mob, "boss.poison.seconds"), SETTINGS.ticks(mob, "boss.web.seconds"),
                Opacity.valueOf(SETTINGS.choice(mob, "boss.web.opacity").toUpperCase(Locale.ROOT)));
    }
}
