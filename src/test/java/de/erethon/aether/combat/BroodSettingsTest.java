package de.erethon.aether.combat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BroodSettingsTest {

    @Test
    void whatIsMissingIsAsUsual() {
        BroodSettings usual = new BroodSettings(400, 140, 280, new HelperStats(0.005, 0, 1), new HelperStats(0.003, 0.16, 1), 3, 9, 120, 100, BroodSettings.Opacity.NORMAL);
        assertEquals(usual, BroodSettings.of(null));
        assertEquals(usual, BroodSettings.of(new YamlConfiguration()));
        assertEquals(List.of(), BroodSettings.SETTINGS.validate(new YamlConfiguration()));
    }

    @Test
    void valuesAreRead() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.jump.everySeconds", 12);
        mob.set("boss.brood.ripenSeconds", 10.5);
        mob.set("boss.brood.hatchlings", 2);
        mob.set("boss.brood.hatchlingHealthPercent", 2);
        mob.set("boss.brood.hatchlingDamagePercent", 150);
        mob.set("boss.brood.eggSizePercent", 200);
        mob.set("boss.web.opacity", "Dense");
        assertEquals(List.of(), BroodSettings.SETTINGS.validate(mob));
        BroodSettings settings = BroodSettings.of(mob);
        assertEquals(240, settings.jumpTicks());
        assertEquals(210, settings.ripenTicks());
        assertEquals(2, settings.hatchlings());
        assertEquals(new HelperStats(0.02, 1.5, 1), settings.hatchling());
        assertEquals(new HelperStats(0.005, 0, 2), settings.egg());
        assertEquals(BroodSettings.Opacity.DENSE, settings.opacity());
    }

    @Test
    void whatMakesNoSenseIsReportedAndStaysInRange() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.brood.hatchlings", 2.5);
        mob.set("boss.jump.everySeconds", 1);
        mob.set("boss.brood.clutchSeconds", 1);
        mob.set("boss.poison.seconds", "long");
        mob.set("boss.web.opacity", "thick");
        assertEquals(List.of("boss.jump.everySeconds must be between 5 and 300.", "boss.brood.clutchSeconds must be between 2 and 300.", "boss.brood.hatchlings must be a whole number.",
                "boss.poison.seconds must be a number.", "boss.web.opacity must be one of light, normal, dense."), BroodSettings.SETTINGS.validate(mob));
        assertEquals(100, BroodSettings.of(mob).jumpTicks());
        assertEquals(40, BroodSettings.of(mob).clutchTicks());
        assertEquals(BroodSettings.Opacity.NORMAL, BroodSettings.of(mob).opacity());
    }
}
