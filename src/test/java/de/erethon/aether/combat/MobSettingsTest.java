package de.erethon.aether.combat;

import de.erethon.aether.combat.MobSettings.Choice;
import de.erethon.aether.creature.AetherBaseMob;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MobSettingsTest {

    private static MobSettings.Builder howls() {
        return MobSettings.builder()
                .group("Howling")
                .number("howl.seconds", "Howls for (seconds)", 2.5, 1, 10, 0.5, "How long it howls.")
                .whole("howl.wolves", "Wolves it calls", 3, 0, 8, "How many come.")
                .toggle("howl.atNight", "Only at night", false, "By day it stays quiet.")
                .choice("howl.pitch", "Pitch", "low", "How it sounds.", new Choice("low", "Low"), new Choice("high", "High"));
    }

    @Test
    void valuesAreReadAndStayInRange() {
        MobSettings settings = howls().build();
        YamlConfiguration mob = new YamlConfiguration();
        for (YamlConfiguration nothing : new YamlConfiguration[]{null, mob}) {
            assertEquals(50, settings.ticks(nothing, "howl.seconds"));
            assertEquals(3, settings.whole(nothing, "howl.wolves"));
            assertFalse(settings.isOn(nothing, "howl.atNight"));
            assertEquals("low", settings.choice(nothing, "howl.pitch"));
        }
        mob.set("howl.seconds", 99);
        mob.set("howl.atNight", true);
        mob.set("howl.pitch", "HIGH");
        assertEquals(10, settings.number(mob, "howl.seconds"));
        assertTrue(settings.isOn(mob, "howl.atNight"));
        assertEquals("high", settings.choice(mob, "howl.pitch"));
        mob.set("howl.pitch", "shrill");
        assertEquals("low", settings.choice(mob, "howl.pitch"));
    }

    @Test
    void fieldsThatMakeNoSenseAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> howls().number("howl.volume", "Volume", 20, 1, 10, 1, "Louder than it can be."));
        assertThrows(IllegalArgumentException.class, () -> howls().toggle("howl.echo", "Echo", true, " "));
        assertThrows(IllegalArgumentException.class, () -> howls().toggle("howl.seconds", "Again", true, "The same path.").build());
        assertThrows(IllegalStateException.class, () -> MobSettings.builder().toggle("howl.echo", "Echo", true, "Without a group."));
        assertThrows(IllegalArgumentException.class, () -> howls().build().number(null, "howl.pitch"));
    }

    @Test
    void onlyTheFieldsOfItsClassAreChecked() {
        MobSettingsRegistry.register(AetherBaseMob.class, howls().build());
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("howl.wolves", 1.5);
        assertEquals(List.of(), MobSettingsRegistry.validate(mob));
        mob.set("class", "de.erethon.aether.creature.ModelledMob");
        assertEquals(List.of(), MobSettingsRegistry.validate(mob));
        mob.set("class", AetherBaseMob.class.getName());
        assertEquals(List.of("howl.wolves must be a whole number."), MobSettingsRegistry.validate(mob));
    }
}
