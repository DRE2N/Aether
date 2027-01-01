package de.erethon.aether.creature;

import de.erethon.aether.combat.MobAttributeCurve;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/** With the curve that Aether ships, for players with the usual equipment of their level. */
class MobArrowTest {

    private static final int[] LEVELS = {5, 10, 15, 20};
    private static final double[] PLAYER_HEALTH = {930, 2217, 3222, 5452};
    private static final double[] PLAYER_RESISTANCE = {109, 282, 341, 683};

    private static final YamlConfiguration CURVES = YamlConfiguration.loadConfiguration(new InputStreamReader(
            Objects.requireNonNull(MobArrowTest.class.getResourceAsStream("/mob-attribute-curves.yml")), StandardCharsets.UTF_8));

    private static double attack(String rank, int level) {
        ConfigurationSection curve = CURVES.getConfigurationSection("attributeCurves.advantage_physical");
        return new MobAttributeCurve(curve.getDouble("base"), curve.getDouble("growth"), curve.getDouble("exponent")).valueAt(level)
                * CURVES.getDouble("ranks." + rank + ".advantage_physical", 1);
    }

    /** Percent of the health of a player that one hit takes. */
    private static double share(double damage, int i) {
        return 100 * damage * 1000 / (1000 + PLAYER_RESISTANCE[i]) / PLAYER_HEALTH[i];
    }

    @Test
    void arrowsHurtOnEveryLevelAlike() {
        for (int i = 0; i < LEVELS.length; i++) {
            double archer = share(attack("trash", LEVELS[i]) * MobArrow.DAMAGE_SHARE, i);
            assertTrue(archer > 4.5 && archer < 7.5, "level " + LEVELS[i] + ": " + archer);
            double elite = share(attack("elite", LEVELS[i]) * MobArrow.DAMAGE_SHARE, i);
            assertTrue(elite > 10 && elite < 16, "elite, level " + LEVELS[i] + ": " + elite);
        }
    }
}
