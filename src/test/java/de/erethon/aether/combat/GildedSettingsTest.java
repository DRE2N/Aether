package de.erethon.aether.combat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GildedSettingsTest {

    @Test
    void theSkullsKillWhenTheyAreMeantTo() {
        YamlConfiguration mob = new YamlConfiguration();
        assertEquals(80, GildedSettings.of(null).skullTicks());
        assertEquals(80, GildedSettings.of(mob).skullTicks());
        mob.set("boss.skulls.seconds", 2.8);
        assertEquals(56, GildedSettings.of(mob).skullTicks());
        assertEquals(List.of(), GildedSettings.SETTINGS.validate(mob));
    }

    @Test
    void whatMakesNoSenseIsReportedAndStaysInRange() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.skulls.seconds", 0);
        assertEquals(20, GildedSettings.of(mob).skullTicks());
        assertEquals(List.of("boss.skulls.seconds must be between 1 and 20."), GildedSettings.SETTINGS.validate(mob));
        mob.set("boss.skulls.seconds", "soon");
        assertEquals(List.of("boss.skulls.seconds must be a number."), GildedSettings.SETTINGS.validate(mob));
    }

    /** In a dungeon, 75 points stop a scene for a single player, and the skills of a Bladeweaver had them within a second. */
    @Test
    void theConsecrationTakesMoreThanAFewControlSkills() {
        YamlConfiguration mob = new YamlConfiguration();
        assertEquals(0.035, GildedSettings.of(mob).stopShare(), 1e-9);
        assertEquals(3, GildedSettings.of(mob).stopControl(), 1e-9);
        mob.set("boss.consecration.healthPercent", 5);
        mob.set("boss.consecration.controlPercent", 100);
        assertEquals(0.05, GildedSettings.of(mob).stopShare(), 1e-9);
        assertEquals(1, GildedSettings.of(mob).stopControl(), 1e-9);
        assertEquals(List.of(), GildedSettings.SETTINGS.validate(mob));
        mob.set("boss.consecration.controlPercent", 0);
        assertEquals(List.of("boss.consecration.controlPercent must be between 10 and 1000."), GildedSettings.SETTINGS.validate(mob));
    }
}
