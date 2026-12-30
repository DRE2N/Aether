package de.erethon.aether.combat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StrixSettingsTest {

    @Test
    void whatIsMissingIsAsUsual() {
        StrixSettings usual = new StrixSettings(new StrixSettings.Trials(0.05, 2, 0.4), new StrixSettings.Dictation(400, 80, 200, 0.3, 0.3), new StrixSettings.Scales(280),
                new StrixSettings.Games(1400, 0.15, 0.2), new StrixSettings.Gaze(500, 55, 60, 0.5, 0.3), new StrixSettings.Guardians(0.35, 0.25, 0.08),
                new StrixSettings.Penalties(true, true, true), new StrixSettings.Finale(900, 200, 600));
        assertEquals(usual, StrixSettings.of(null));
        assertEquals(usual, StrixSettings.of(new YamlConfiguration()));
        assertEquals(List.of(), StrixSettings.validate(new YamlConfiguration()));
    }

    @Test
    void valuesAreRead() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.trials.roundsToPass", 3);
        mob.set("boss.gaze.everySeconds", 12.5);
        mob.set("boss.penalties.chains", false);
        assertEquals(List.of(), StrixSettings.validate(mob));
        StrixSettings settings = StrixSettings.of(mob);
        assertEquals(3, settings.trials().toPass());
        assertEquals(250, settings.gaze().everyTicks());
        assertFalse(settings.penalties().chains());
        assertTrue(settings.penalties().ink());
    }

    @Test
    void whatMakesNoSenseIsReportedAndStaysInRange() {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("boss.trials.roundsToPass", 1.5);
        mob.set("boss.gaze.angle", 300);
        mob.set("boss.scales.seconds", "short");
        mob.set("boss.penalties.ink", "maybe");
        assertEquals(List.of("boss.trials.roundsToPass must be a whole number.", "boss.scales.seconds must be a number.",
                "boss.gaze.angle must be between 10 and 120.", "boss.penalties.ink must be true or false."), StrixSettings.validate(mob));
        assertEquals(120, StrixSettings.of(mob).gaze().angle());
        assertEquals(280, StrixSettings.of(mob).scales().ticks());
    }
}
