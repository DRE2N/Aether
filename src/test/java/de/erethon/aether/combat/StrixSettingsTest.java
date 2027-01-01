package de.erethon.aether.combat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StrixSettingsTest {

    @Test
    void whatIsMissingIsAsUsual() {
        StrixSettings usual = new StrixSettings(new StrixSettings.Trials(0.05, 2, 0.7), new StrixSettings.Dictation(0.6, 0.6, 0.5), new StrixSettings.Scales(0.6, 40),
                new StrixSettings.Games(2600, 0.15, 0.8), new StrixSettings.Gaze(500, 12, 55, 60, 0.5, 0.5), new StrixSettings.Guardians(0.24, 0.18, 0.08, 1, 1, 1, 1, 1),
                new StrixSettings.Penalties(true, true, true), new StrixSettings.Finale(1, 700, 800, 900, 300, 600));
        assertEquals(usual, StrixSettings.of(null));
        assertEquals(usual, StrixSettings.of(new YamlConfiguration()));
        assertEquals(List.of(), StrixSettings.SETTINGS.validate(new YamlConfiguration()));
    }

    @Test
    void valuesAreRead() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.trials.roundsToPass", 3);
        mob.set("boss.gaze.everySeconds", 12.5);
        mob.set("boss.dictation.neededTimePercent", 45);
        mob.set("boss.penalties.chains", false);
        assertEquals(List.of(), StrixSettings.SETTINGS.validate(mob));
        StrixSettings settings = StrixSettings.of(mob);
        assertEquals(3, settings.trials().toPass());
        assertEquals(250, settings.gaze().everyTicks());
        assertEquals(0.45, settings.dictation().needed(), 1e-9);
        assertFalse(settings.penalties().chains());
        assertTrue(settings.penalties().ink());
    }

    @Test
    void whatMakesNoSenseIsReportedAndStaysInRange() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.trials.roundsToPass", 1.5);
        mob.set("boss.gaze.angle", 300);
        mob.set("boss.scales.neededTimePercent", "short");
        mob.set("boss.penalties.ink", "maybe");
        assertEquals(List.of("boss.trials.roundsToPass must be a whole number.", "boss.scales.neededTimePercent must be a number.",
                "boss.gaze.angle must be between 10 and 120.", "boss.penalties.ink must be true or false."), StrixSettings.SETTINGS.validate(mob));
        assertEquals(120, StrixSettings.of(mob).gaze().angle());
        assertEquals(0.6, StrixSettings.of(mob).scales().needed());
    }
}
