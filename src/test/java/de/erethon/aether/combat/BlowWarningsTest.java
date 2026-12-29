package de.erethon.aether.combat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BlowWarningsTest {

    private static YamlConfiguration mob(Object value) {
        YamlConfiguration mob = new YamlConfiguration();
        mob.set(BlowWarnings.PATH, value);
        return mob;
    }

    @Test
    void staysOffUnlessItIsAskedFor() {
        assertEquals(BlowWarnings.NONE, BlowWarnings.of(null));
        assertEquals(BlowWarnings.NONE, BlowWarnings.of(mob(null)));
        assertEquals(BlowWarnings.CHARGED, BlowWarnings.of(mob("charged")));
        assertEquals(BlowWarnings.ALL, BlowWarnings.of(mob("All")));
        assertEquals(BlowWarnings.NONE, BlowWarnings.of(mob("sometimes")));
    }

    @Test
    void hermesReportsWhatItDoesNotKnow() {
        assertEquals(List.of(), BlowWarnings.validate(mob(null)));
        assertEquals(List.of(), BlowWarnings.validate(mob("none")));
        assertEquals(1, BlowWarnings.validate(mob("sometimes")).size());
        assertEquals(1, BlowWarnings.validate(mob(true)).size());
    }
}
