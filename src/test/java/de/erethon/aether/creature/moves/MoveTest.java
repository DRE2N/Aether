package de.erethon.aether.creature.moves;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MoveTest {

    private static YamlConfiguration mob(String yaml) {
        YamlConfiguration mob = new YamlConfiguration();
        try {
            mob.loadFromString(yaml);
        } catch (InvalidConfigurationException e) {
            throw new AssertionError(e);
        }
        return mob;
    }

    @Test
    void aMoveIsReadFromTheFile() {
        YamlConfiguration mob = mob("""
                ai:
                  movePause: 40
                  moves:
                    puff:
                      spell: SporePuff
                      animation: puff
                      ticks: 30
                      rest: 140
                      urgent: true
                      interrupt: never
                      conditions: [target_distance_lt;2.4, target_height_lt;1.5, target_reachable, target_has_no_effect;Rooted]
                    call:
                      animation: call
                      ticks: 48
                      actsAt: 14
                      actions: [enrage;160;16, "play_sound;minecraft:event.raid.horn;6;0.8"]
                      conditions: [squad_calm;2;16, ally_below_pct;65;14]
                """);
        assertEquals(List.of(), Move.validate(mob));
        List<Move> moves = Move.load(mob, problem -> fail(problem));
        Move puff = moves.get(0), call = moves.get(1);
        assertEquals("SporePuff", puff.spell());
        assertTrue(puff.isUrgent());
        assertEquals(4, puff.conditions().size());
        assertEquals(Move.BY_SPELL, puff.actsAt());
        assertFalse(puff.interrupt().isEnough(1));
        assertNull(call.spell());
        assertEquals(14, call.actsAt());
        assertEquals(2, call.actions().size());
        assertTrue(call.interrupt().isEnough(0.12));
        assertFalse(call.interrupt().isEnough(0.11));
        assertTrue(Move.Interrupt.ANY.isEnough(0));
    }

    @Test
    void whatMakesNoSenseIsNamedAndLeftOut() {
        YamlConfiguration mob = mob("""
                ai:
                  movePause: 0
                  staggerTicks: long
                  moves:
                    nothing: {ticks: 20}
                    endless: {spell: Lash, ticks: 20, actsAt: 20}
                    stubborn: {spell: Lash, ticks: 20, interrupt: sometimes}
                    clock: {spell: Lash, ticks: 20, conditions: [cooldown_ready;lash]}
                    typo: {spell: Lash, ticks: 20, conditions: [target_distance_lt;near, target_distnace_lt;3]}
                    fine: {spell: Lash, ticks: 20}
                """);
        assertEquals(List.of("fine"), Move.load(mob, problem -> {}).stream().map(Move::id).toList());
        assertEquals(List.of("ai.moves.nothing needs a spell or actions.",
                "ai.moves.nothing.actsAt is missing. Without a spell nothing else tells when it acts.",
                "ai.moves.endless.actsAt must be before its end.",
                "ai.moves.stubborn.interrupt must be never, heavy or any.",
                "ai.moves.clock.conditions: cooldown_ready only works in the states of ai.behavior.",
                "ai.moves.typo.conditions: target_distance_lt;near is not known or incomplete.",
                "ai.moves.typo.conditions: target_distnace_lt;3 is not known or incomplete.",
                "ai.movePause must be a whole number from 1 to 12000.",
                "ai.staggerTicks must be a whole number from 1 to 12000."), Move.validate(mob));
    }

    @Test
    void mobsWithoutMovesAreFine() {
        assertEquals(List.of(), Move.validate(mob("ai: {goals: []}")));
        assertEquals(List.of("ai.moves must contain moves by their names."), Move.validate(mob("ai: {moves: [lash]}")));
    }
}
