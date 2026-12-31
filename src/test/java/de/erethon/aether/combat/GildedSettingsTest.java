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
}
