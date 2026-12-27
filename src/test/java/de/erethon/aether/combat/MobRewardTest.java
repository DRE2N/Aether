package de.erethon.aether.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MobRewardTest {

    @Test
    void tougherCreaturesGiveMore() {
        assertEquals(0.003, MobExperience.share(400, 400), 1e-9);
        assertEquals(0.09, MobExperience.share(12_000, 400), 1e-9);
        assertEquals(0.12, MobExperience.share(1_000_000, 400), 1e-9);
        assertEquals(0.0015, MobExperience.share(1, 400), 1e-9);
        assertEquals(0.003, MobExperience.share(400, 0), 1e-9);
    }

    @Test
    void elementsRaiseDamageUpToHalf() {
        assertEquals(1, Weakness.factor(0), 1e-9);
        assertEquals(1, Weakness.factor(-50), 1e-9);
        assertEquals(1.2, Weakness.factor(200), 1e-9);
        assertEquals(1.5, Weakness.factor(4000), 1e-9);
    }
}
