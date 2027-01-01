package de.erethon.aether.combat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LeshySettingsTest {

    @Test
    void whatIsMissingIsAsUsual() {
        LeshySettings usual = new LeshySettings(3, new HelperStats(0.02, 0, 1), 0.15, 14, 1.5, 5, 14, 3, new HelperStats(0.01, 0, 1));
        assertEquals(usual, LeshySettings.of(null));
        assertEquals(usual, LeshySettings.of(new YamlConfiguration()));
        assertEquals(List.of(), LeshySettings.SETTINGS.validate(new YamlConfiguration()));
    }

    @Test
    void valuesAreRead() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.totems.count", 4);
        mob.set("boss.totems.healthPercent", 2);
        mob.set("boss.totems.sizePercent", 150);
        mob.set("boss.totems.regenPercentPerSecond", 0.4);
        mob.set("boss.totems.radius", 16);
        mob.set("boss.snare.seconds", 2);
        mob.set("boss.crows.seconds", 6.5);
        mob.set("boss.blink.seconds", 10);
        mob.set("boss.wolves.count", 0);
        mob.set("boss.wolves.healthPercent", 2);
        assertEquals(List.of(), LeshySettings.SETTINGS.validate(mob));
        assertEquals(new LeshySettings(4, new HelperStats(0.02, 0, 1.5), 0.4, 16, 2, 6.5, 10, 0, new HelperStats(0.02, 0, 1)), LeshySettings.of(mob));
    }

    @Test
    void whatMakesNoSenseIsReportedAndStaysInRange() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.totems.count", 2.5);
        mob.set("boss.snare.seconds", "long");
        mob.set("boss.wolves.count", 20);
        assertEquals(List.of("boss.totems.count must be a whole number.", "boss.snare.seconds must be a number.",
                "boss.wolves.count must be between 0 and 6."), LeshySettings.SETTINGS.validate(mob));
        assertEquals(1.5, LeshySettings.of(mob).snareSeconds());
        assertEquals(6, LeshySettings.of(mob).wolfCount());
    }
}
