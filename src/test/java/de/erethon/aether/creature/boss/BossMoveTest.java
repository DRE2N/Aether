package de.erethon.aether.creature.boss;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class BossMoveTest {

    private final BossMove slash = BossMove.of("slash", 52, 0, 6, 27, Strike.sweep(32, 5, 200, 0.4));
    private final BossMove thrust = BossMove.of("thrust", 50, 0, 11, 23, Strike.line(25, 7, 2, 0.5)).against(BossMove.Purpose.PUNISH);
    private final BossMove wheel = BossMove.of("wheel", 66, 0, 5, 20, Strike.circle(27, 5, 0, 0.3)).against(BossMove.Purpose.CROWD);
    private final BossMove backhand = BossMove.of("backhand", 44, 0, 5, 9, Strike.sweep(13, 5, 210, 0.3)).against(BossMove.Purpose.BEHIND);

    private Map<String, Integer> count(MoveChooser.Situation situation) {
        MoveChooser chooser = new MoveChooser(new Random(3));
        Map<String, Integer> result = new HashMap<>();
        for (int i = 0; i < 2000; i++) {
            BossMove move = chooser.choose(List.of(slash, thrust, wheel, backhand), situation);
            result.merge(move == null ? "none" : move.animation(), 1, Integer::sum);
        }
        return result;
    }

    @Test
    void everyKnockdownTakesMoreThanTheOneBefore() {
        Posture posture = new Posture();
        for (double expected : new double[]{1.6, 2.4, 3.6, 4.8, 4.8}) {
            assertEquals(expected, posture.resistance(), 1e-9);
            posture.broken();
        }
        posture.reset();
        assertEquals(1.6, posture.resistance(), 1e-9);
    }

    @Test
    void aRingSparesWhoeverStandsInside() {
        Strike ring = Strike.ring(30, 2, 6, 0.5);
        assertFalse(ring.hits(1, 1));
        assertTrue(ring.hits(0, -4));
        assertFalse(ring.hits(5, 5));
        BossMove spin = BossMove.of("spin", 70, 0, 6, 0, Strike.circle(24, 5, 0, 0.3), Strike.ring(44, 5, 10, 0.3));
        // Its mark comes when the first blow has landed, so that nobody reads both at once.
        assertEquals(24, BlowMarks.appears(spin, spin.strikes().getLast()));
    }

    @Test
    void walksWhenNothingReaches() {
        assertEquals(Map.of("none", 2000), count(new MoveChooser.Situation(14, false, 0, false, false)));
        assertEquals(Map.of("thrust", 2000), count(new MoveChooser.Situation(9, false, 0, true, false)));
    }

    @Test
    void theSituationLoadsTheDice() {
        Map<String, Integer> usual = count(new MoveChooser.Situation(3, false, 1, false, false));
        assertTrue(count(new MoveChooser.Situation(3, false, 1, true, false)).get("thrust") > usual.get("thrust") * 1.5);
        assertTrue(count(new MoveChooser.Situation(3, false, 4, false, false)).get("wheel") > usual.get("wheel") * 1.5);
        assertTrue(count(new MoveChooser.Situation(3, true, 1, false, false)).get("backhand") > usual.get("backhand") * 1.5);
    }

    @Test
    void whoeverStandsBehindIsReachedWhileTheTargetIsFarAway() {
        assertTrue(count(new MoveChooser.Situation(14, true, 1, false, false)).get("backhand") == 2000);
    }

    @Test
    void movesBelongToTheirPhases() {
        BossForm form = BossForm.of("boss", BossMove.of("early", 20, 0, 5, 5).phases(0, 1), BossMove.of("late", 20, 0, 5, 5).phases(1, 3));
        assertEquals(List.of("early"), form.moves(0).stream().map(BossMove::animation).toList());
        assertEquals(List.of("early", "late"), form.moves(1).stream().map(BossMove::animation).toList());
        assertEquals(List.of("late"), form.moves(3).stream().map(BossMove::animation).toList());
    }

    @Test
    void combosOnlyNameMovesThatExist() {
        assertThrows(IllegalArgumentException.class, () -> BossForm.of("boss", BossMove.of("cut", 20, 0, 5, 5).then(10, "missing")));
    }

    @Test
    void sweepsLeaveTheBackFree() {
        Strike sweep = Strike.sweep(0, 5, 200, 1);
        assertTrue(sweep.hits(4, 0));
        assertTrue(sweep.hits(0, 4));
        assertTrue(sweep.hits(0, -4));
        assertFalse(sweep.hits(-3, 1));
        assertFalse(sweep.hits(5.5, 0));
    }

    @Test
    void linesAndCircles() {
        Strike line = Strike.line(0, 6, 2, 1);
        assertTrue(line.hits(6, 0.9));
        assertFalse(line.hits(4, 1.6));
        assertFalse(line.hits(-1, 0));
        Strike circle = Strike.circle(0, 3, 5, 1);
        assertTrue(circle.hits(7, 1));
        assertFalse(circle.hits(0, 0));
    }

    @Test
    void controlSkillsBreakItAndStopItsScenes() {
        assertEquals(300, Posture.controlToBreak(1), 1e-9);
        assertEquals(450, Posture.controlToBreak(2), 1e-9);
        assertEquals(150, Posture.controlToStop(1, false), 1e-9);
        // Three skills of 30 points from two players fill 80 percent of the bar of a scene, so the fourth stops it.
        assertEquals(0.8, 3 * 30 / Posture.controlToStop(2, true), 1e-9);
    }
}
