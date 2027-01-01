package de.erethon.aether.combat;

import de.erethon.aether.combat.MobSettings.Choice;
import de.erethon.aether.creature.AetherBaseMob;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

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

    @Test
    void othersCanOnlyChangeTheFieldsOfItsClass() {
        MobSettingsRegistry.register(AetherBaseMob.class, howls().build());
        String name = AetherBaseMob.class.getName();
        assertEquals(List.of(), MobSettingsRegistry.validateOverrides(name, Map.of("howl.wolves", 2, "howl.pitch", "high")));
        assertEquals(List.of("howl.wolves must be between 0 and 8."), MobSettingsRegistry.validateOverrides(name, Map.of("howl.wolves", 9)));
        assertEquals(List.of("There is no setting rank."), MobSettingsRegistry.validateOverrides(name, Map.of("rank", "boss")));
        assertEquals(List.of("There is no setting howl.wolves."), MobSettingsRegistry.validateOverrides("some.Mob", Map.of("howl.wolves", 2)));
    }

    @Test
    void attacksTakeWhatTheFileSays() {
        MobSettings settings = MobSettings.builder().attacks().attack("bite", "Bite", 55, 26, "In front of it.").build();
        MobSettings.Field bite = settings.groups().getFirst().fields().getFirst();
        assertEquals("boss.damagePercent.bite", bite.path());
        assertTrue(bite.description().contains("1.3 seconds"));
        YamlConfiguration mob = new YamlConfiguration();
        assertEquals(0.55, settings.damage(null, "bite"), 1e-9);
        assertEquals(0.55, settings.damage(mob, "bite"), 1e-9);
        mob.set("boss.damagePercent.bite", 120);
        assertEquals(1.2, settings.damage(mob, "bite"), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> settings.damage(mob, "sting"));
    }

    @Test
    void creaturesThatItCallsHaveHealthDamageAndSize() {
        MobSettings settings = MobSettings.builder().group("Pups", "Wolf_Pup").helper("howl.pup", "a pup", "the wolf", 2, 5).group("Dens", "Wolf_Den").helper("howl.dens.", "a den", "the wolf", 4, 0).build();
        assertEquals(List.of("Wolf_Pup"), settings.groups().getFirst().mobs());
        assertEquals(List.of("howl.pupHealthPercent", "howl.pupDamagePercent", "howl.pupSizePercent"), settings.groups().getFirst().fields().stream().map(MobSettings.Field::path).toList());
        assertEquals(List.of("howl.dens.healthPercent", "howl.dens.sizePercent"), settings.groups().getLast().fields().stream().map(MobSettings.Field::path).toList());
        assertEquals(new HelperStats(0.02, 0.05, 1), settings.helper(null, "howl.pup"));
        YamlConfiguration mob = new YamlConfiguration();
        mob.set("howl.dens.sizePercent", 150);
        assertEquals(new HelperStats(0.04, 0, 1.5), settings.helper(mob, "howl.dens."));
    }
}
