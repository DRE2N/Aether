package de.erethon.aether.combat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CryptSettingsTest {

    @Test
    void whatIsMissingIsAsUsual() {
        CryptSettings usual = new CryptSettings(160, 0.25, 8, new HelperStats(1.2 / 100, 0.16, 1), 200, 0.5, 240, 1, 0.15);
        assertEquals(usual, CryptSettings.of(null));
        assertEquals(usual, CryptSettings.of(new YamlConfiguration()));
        assertEquals(List.of(), CryptSettings.ZAMUEL.validate(new YamlConfiguration()));
        assertEquals(List.of(), CryptSettings.ALGATUS.validate(new YamlConfiguration()));
    }

    @Test
    void valuesAreRead() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.dome.seconds", 6.5);
        mob.set("boss.knights.count", 5);
        mob.set("boss.knights.damagePercent", 50);
        mob.set("boss.bond.mostPerSecondPercent", 20);
        assertEquals(List.of(), CryptSettings.ZAMUEL.validate(mob));
        assertEquals(List.of(), CryptSettings.ALGATUS.validate(mob));
        CryptSettings settings = CryptSettings.of(mob);
        assertEquals(130, settings.domeTicks());
        assertEquals(5, settings.knights());
        assertEquals(new HelperStats(1.2 / 100, 0.5, 1), settings.knight());
        assertEquals(0.2, settings.bondMost());
    }

    @Test
    void whatMakesNoSenseIsReportedAndStaysInRange() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.dome.seconds", 0);
        mob.set("boss.knights.count", 2.5);
        mob.set("boss.chains.sharePercent", "half");
        assertEquals(List.of("boss.dome.seconds must be between 1 and 60."), CryptSettings.ZAMUEL.validate(mob));
        assertEquals(List.of("boss.knights.count must be a whole number.", "boss.chains.sharePercent must be a number."), CryptSettings.ALGATUS.validate(mob));
        assertEquals(20, CryptSettings.of(mob).domeTicks());
        assertEquals(0.5, CryptSettings.of(mob).chainShare());
    }
}
