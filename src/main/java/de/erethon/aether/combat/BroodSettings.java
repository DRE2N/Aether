package de.erethon.aether.combat;

import de.erethon.aether.combat.MobSettings.Choice;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Locale;

/**
 * The jumps, the brood, the poison and the webs of the Broodmother: boss.jump, boss.brood, boss.poison and boss.web of a mob.
 *
 * @param jumpTicks  between two jumps on average, besides those that depend on her health
 * @param hatchling  a small spider
 * @param hatchlings small spiders in one egg
 * @param atMost     small spiders at the same time. Eggs that would exceed it wait.
 */
public record BroodSettings(int jumpTicks, int clutchTicks, int ripenTicks, HelperStats egg, HelperStats hatchling, int hatchlings, int atMost, int poisonTicks, int webTicks, Opacity opacity) {

    /** How much a web in the face hides. */
    public enum Opacity {
        LIGHT, NORMAL, DENSE;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final MobSettings SETTINGS = MobSettings.builder()
            .multiplier()
            .attacks()
            .attack("bite", "Bite", 55, 26, "In front of her. It also poisons, and every second one is followed by a snap.")
            .attack("snap", "Snap", 48, 18, "A short leap forward.")
            .attack("sting", "Sting", 90, 40, "A long line in front of her. It also poisons three times.")
            .attack("stomp", "Stomp", 50, 24, "All around her.")
            .attack("web", "Web", 40, 28, "Where players stand. It also slows.")
            .attack("slam", "Jump on a player", 115, 46, "A large circle that follows somebody and then stays.")
            .attack("rock", "Falling rock", 50, 30, "They fall when she lands, and give cover from her whirl.")
            .attack("wave", "Wave of her whirl", 50, 50, "Six waves, half a second apart. Only a rock gives cover.")
            .group("Jumps")
            .number("boss.jump.everySeconds", "Jumps on a player every (seconds)", 20, 5, 300, 1,
                    "On average. The real time is up to 40 % shorter or longer. Her jumps at certain shares of her health come on top.")
            .group("Eggs", "Broodmother_Egg")
            .number("boss.brood.clutchSeconds", "New egg every (seconds)", 7, 2, 300, 0.25, "Two at once from half of her health on. Up to twelve eggs lie in the nest.")
            .number("boss.brood.ripenSeconds", "Eggs hatch after (seconds)", 14, 3, 120, 1, "Players hear knocking for the last four seconds.")
            .helper("boss.brood.egg", "an egg", "the Broodmother", 1, 0)
            .group("Spiderlings", "Broodmother_Spiderling")
            .whole("boss.brood.hatchlings", "Spiderlings in an egg", 3, 1, 6, "How many come out of each egg.")
            .whole("boss.brood.atMost", "Spiderlings at once", 9, 1, 20, "Eggs that would exceed it wait.")
            .helper("boss.brood.hatchling", "a spiderling", "the Broodmother", 0.6, 16)
            .group("Poison and webs")
            .number("boss.poison.seconds", "Poison lasts (seconds)", 6, 1, 30, 1, "Each stack takes 1 % of the full health per second. There are at most five.")
            .number("boss.web.seconds", "Web in the face lasts (seconds)", 5, 1, 20, 1, "It slows down as well. A dodge tears it off.")
            .choice("boss.web.opacity", "How much a web in the face hides", Opacity.NORMAL.id(),
                    "It always stays thinner in the middle, so that players can still see marks on the ground.",
                    new Choice(Opacity.LIGHT.id(), "Light"), new Choice(Opacity.NORMAL.id(), "Normal"), new Choice(Opacity.DENSE.id(), "Dense"))
            .build();

    /** @param mob the configuration of a mob, or null for what is usual */
    public static BroodSettings of(ConfigurationSection mob) {
        return new BroodSettings(SETTINGS.ticks(mob, "boss.jump.everySeconds"), SETTINGS.ticks(mob, "boss.brood.clutchSeconds"), SETTINGS.ticks(mob, "boss.brood.ripenSeconds"),
                SETTINGS.helper(mob, "boss.brood.egg"), SETTINGS.helper(mob, "boss.brood.hatchling"),
                SETTINGS.whole(mob, "boss.brood.hatchlings"), SETTINGS.whole(mob, "boss.brood.atMost"),
                SETTINGS.ticks(mob, "boss.poison.seconds"), SETTINGS.ticks(mob, "boss.web.seconds"),
                Opacity.valueOf(SETTINGS.choice(mob, "boss.web.opacity").toUpperCase(Locale.ROOT)));
    }
}
