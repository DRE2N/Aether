package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeshyBossTest {

    private static void lasts(String move, int ticks, Integer... hits) {
        BossMove found = LeshyMoves.form().move(move);
        assertEquals(ticks, found.ticks(), move);
        assertEquals(List.of(hits), found.strikes().stream().map(Strike::tick).toList(), move);
    }

    @Test
    void theMovesFitTheAnimations() {
        lasts("claw", 56, 18, 32);
        lasts("slam", 60, 26);
        lasts("roots", 52);
        lasts("crows", 50);
        lasts("ambush", 40, 14);
        lasts("thorns", 80);
        lasts("frenzy", 92, 16, 34, 56);
        assertEquals(List.of(30, 38, 46), LeshyMoves.RINGS.stream().map(LeshyMoves.Ring::hits).toList());
    }

    /** Otherwise a blow would never come, or an area would strike during the next move. */
    @Test
    void everythingHitsDuringItsMove() {
        for (BossMove move : LeshyMoves.form().moves()) {
            for (Strike strike : move.strikes()) assertTrue(strike.tick() > 0 && strike.tick() < move.ticks(), move.animation());
        }
        assertTrue(LeshyMoves.ROOTS_HIT < LeshyMoves.form().move("roots").ticks());
        assertTrue(LeshyMoves.CROWS_ARRIVE < LeshyMoves.form().move("crows").ticks());
        assertTrue(LeshyMoves.RINGS.getLast().hits() < LeshyMoves.form().move("thorns").ticks());
        assertTrue(LeshyMoves.CALL_AT < LeshyMoves.CALL_TICKS);
        assertTrue(LeshyMoves.ROT_AT < LeshyMoves.ROAR_TICKS);
        assertTrue(LeshyMoves.ROT_AT >= LeshyMoves.ROT_WARNING);
    }

    /** There is time to roll or step aside after he has stopped aiming. */
    @Test
    void heStopsAimingBeforeEveryBlow() {
        for (BossMove move : LeshyMoves.form().moves()) {
            for (Strike strike : move.strikes()) {
                for (int frame = strike.tick() - 4; frame <= strike.tick(); frame++) assertFalse(move.turnsAt(frame), move.animation() + " " + frame);
            }
        }
    }

    @Test
    void theThornsLeaveNoGap() {
        double end = 0;
        for (LeshyMoves.Ring ring : LeshyMoves.RINGS) {
            assertEquals(end, ring.inner(), 1e-9);
            end = ring.outer();
        }
        assertEquals(end, LeshyMoves.form().move("thorns").far(), 1e-9);
    }

    private static Set<String> moves(int phase) {
        return LeshyMoves.form().moves(phase).stream().map(BossMove::animation).collect(Collectors.toSet());
    }

    @Test
    void everyPartOfTheFightHasItsMoves() {
        assertArrayEquals(new double[]{0.5, 0.2}, LeshyMoves.thresholds());
        assertEquals(Set.of("claw", "slam", "roots", "crows", "ambush"), moves(0));
        assertEquals(Set.of("claw", "slam", "roots", "crows", "ambush", "thorns"), moves(1));
        assertEquals(Set.of("claw", "slam", "roots", "crows", "ambush", "thorns", "frenzy"), moves(2));
    }

    /** Whatever needs a time or a target must not be left to chance. */
    @Test
    void onlyTheClawsComeByChance() {
        for (BossMove move : LeshyMoves.form().moves()) {
            assertEquals(Set.of("claw", "frenzy").contains(move.animation()), move.weight() > 0, move.animation());
        }
    }

    @Test
    void healingStopsWhereThePartBegan() {
        assertEquals(1000, LeshyMoves.heal(999.99, 1000, 0, 5), 1e-9);
        assertEquals(500, LeshyMoves.heal(499.99, 1000, 1, 5), 1e-9);
        assertEquals(200, LeshyMoves.heal(199.99, 1000, 2, 5), 1e-9);
        // Above the limit it takes nothing away.
        assertEquals(510, LeshyMoves.heal(510, 1000, 1, 5), 1e-9);
    }

    @Test
    void healingDoesNotTakeBackTheNextPart() {
        assertEquals(500, LeshyMoves.heal(500, 1000, 0, 5), 1e-9);
        assertEquals(199.98, LeshyMoves.heal(199.98, 1000, 1, 5), 1e-9);
    }

    @Test
    void everyTotemHeals() {
        assertEquals(0.05, LeshyMoves.regen(0, 0.25), 1e-9);
        assertEquals(0.75, LeshyMoves.regen(3, 0.25), 1e-9);
        double health = 700;
        for (int tick = 0; tick < 20; tick++) health = LeshyMoves.heal(health, 1000, 0, LeshyMoves.regen(3, 0.25));
        assertEquals(707.5, health, 1e-6);
    }

    @Test
    void heVanishesLessOftenInTheEnd() {
        assertEquals(280, LeshyMoves.blinkTicks(14, 0));
        assertEquals(280, LeshyMoves.blinkTicks(14, 1));
        assertEquals(560, LeshyMoves.blinkTicks(14, 2));
    }

    /** Cover is at least eight blocks away from whoever he wants. */
    @Test
    void theAmbushReachesWhoeverIsCloseToTheCover() {
        assertEquals(11.2, LeshyMoves.ambush(1).farthest(), 1e-9);
        assertEquals(7.2, LeshyMoves.ambush(1).length(), 1e-9);
        assertEquals(14.4, LeshyMoves.ambush(2).length(), 1e-9);
    }

    @Test
    void onlyAFarTeleportFreesFromTheRoots() {
        Location from = new Location(null, 0, 64, 0);
        assertFalse(LeshyMoves.isFar(from, new Location(null, 1, 64.5, 1), 4));
        assertTrue(LeshyMoves.isFar(from, new Location(null, 0, 69, 0), 4));
        assertTrue(LeshyMoves.isFar(from, new Location(null, 3, 64, 3), 4));
    }

    @Test
    void theWolvesComeWhereNoTotemIs() {
        assertEquals(Math.PI, LeshyMoves.awayFrom(List.of(0.0)), 1e-6);
        assertEquals(Math.toRadians(225), LeshyMoves.awayFrom(List.of(0.0, Math.PI / 2)), 1e-6);
    }
}
