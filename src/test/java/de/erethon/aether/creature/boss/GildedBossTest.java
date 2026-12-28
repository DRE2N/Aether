package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class GildedBossTest {

    private static final double SIZE = 1.3;
    private final Location middle = new Location(null, 0, 0, 0);

    @Test
    void theBackhandOnlyReachesWhoeverStandsBehind() {
        Strike backhand = GildedMoves.STATUE.move("backhand").strikes().getFirst();
        assertTrue(backhand.hits(-3, 0));
        assertTrue(backhand.hits(-0.5, 3));
        assertFalse(backhand.hits(3, 0));
        assertFalse(backhand.hits(-5, 0));
    }

    @Test
    void theThrustTakesAlongWhoeverItPasses() {
        Strike thrust = GildedMoves.STATUE.move("thrust").strikes().getFirst();
        assertTrue(thrust.hits(-3, 0));
        assertTrue(thrust.hits(6, 0.9));
        assertFalse(thrust.hits(3, 1.5));
    }

    @Test
    void theComboAimsAgainBeforeItsLastBlow() {
        for (BossForm form : List.of(GildedMoves.STATUE, GildedMoves.RIFT)) {
            BossMove four = form.move("four");
            assertEquals(4, four.strikes().size());
            for (int i = 1; i < 4; i++) assertTrue(four.strikes().get(i).tick() - four.strikes().get(i - 1).tick() >= 16);
            int last = four.strikes().getLast().tick();
            assertTrue(four.turnsAt(last - 20));
            // Whoever steps aside in the end is safe.
            for (int frame = last - 9; frame <= last; frame++) assertFalse(four.turnsAt(frame));
            assertTrue(four.ticks() >= last + 50);
        }
    }

    @Test
    void someMovesOnlyComeWhenTheyFit() {
        MoveChooser chooser = new MoveChooser(new Random(5));
        for (int i = 0; i < 500; i++) {
            BossMove move = chooser.choose(GildedMoves.STATUE.moves(0), new MoveChooser.Situation(3, false, 1, false, false));
            assertTrue(List.of("wide", "cleave", "four").contains(move.animation()));
        }
        boolean turned = false;
        for (int i = 0; i < 500; i++) turned |= chooser.choose(GildedMoves.STATUE.moves(0), new MoveChooser.Situation(3, false, 1, false, true)).animation().equals("turn");
        assertTrue(turned);
    }

    /** The sword sends everybody out of its reach, and the gold sends them back to him. */
    @Test
    void theRingSparesWhoeverComesBack() {
        Blasts.Area ring = Blasts.Area.ring(middle, 5, 11);
        assertFalse(ring.hits(4.5, 0));
        assertTrue(ring.hits(GildedMoves.RIFT.move("wide").strikes().getFirst().reach() * SIZE + 0.5, 0));
        assertTrue(ring.hits(0, -10));
        assertFalse(ring.hits(0, 12));
    }

    @Test
    void lanesPointWhereTheyAreMeantTo() {
        Blasts.Area lane = Blasts.Area.lane(middle, new Vector(1, 0, 1), 10, 2);
        assertTrue(lane.hits(5, 5));
        assertFalse(lane.hits(-3, -3));
        assertFalse(lane.hits(5, 1));
        Blasts.Area through = Blasts.Area.across(middle, new Vector(1, 0, 0), 20, 4);
        // Seen from where it begins.
        assertEquals(-10, through.place().getX(), 1e-9);
        assertTrue(through.hits(1, 1.9));
        assertTrue(through.hits(19, -1.9));
        assertFalse(through.hits(13, 3));
    }

    @Test
    void pillarsHideFourPlayersBehindThem() {
        assertTrue(Pillars.hides(9, 9, 12, 12));
        assertTrue(Pillars.hides(9, 9, 11.5, 13));
        assertTrue(Pillars.hides(9, 9, 14, 13));
        assertFalse(Pillars.hides(9, 9, 6, 6));
        assertFalse(Pillars.hides(9, 9, 9, 14));
        assertFalse(Pillars.hides(9, 9, -12, -12));
        assertTrue(Pillars.hides(-9, 9, -12, 12));
    }

    /** Wherever a player stands, one of his hands can reach them, and there is always a place where it cannot. */
    @Test
    void theHandsReachEverybodyButLeaveAWayOut() {
        for (double distance = 0; distance <= 8; distance += 0.25) {
            MoveChooser.Situation situation = new MoveChooser.Situation(distance, false, 1, false, false);
            assertNotNull(new MoveChooser(new Random(5)).choose(GildedMoves.SUN.moves(2), situation), "nothing at " + distance);
        }
        for (BossMove move : GildedMoves.SUN.moves()) {
            for (Strike strike : move.strikes()) assertFalse(strike.hits(-4.8, 0) && strike.hits(8.4, 0), move.animation());
            // Whoever moves in the last moment is safe.
            for (Strike strike : move.strikes()) for (int frame = strike.tick() - 7; frame <= strike.tick(); frame++) assertFalse(move.turnsAt(frame), move.animation());
        }
        assertTrue(GildedMoves.SUN.move("slam").strikes().getFirst().hits(-3, 0));
        assertFalse(GildedMoves.SUN.move("sweep").strikes().getFirst().hits(-3, 0));
        // He only takes hold of somebody when the fight wants it.
        for (int i = 0; i < 300; i++) {
            BossMove move = new MoveChooser(new Random(i)).choose(GildedMoves.SUN.moves(2), new MoveChooser.Situation(3, true, 4, true, true));
            assertFalse(List.of("grab", "recoil").contains(move.animation()));
        }
    }

    @Test
    void everyRoundIsDifferentAndCanBeSolved() {
        for (GildedMoves.Round round : GildedMoves.ROUNDS) {
            List<GildedMoves.Power> powers = round.powers();
            assertEquals(2, powers.stream().distinct().count());
            assertTrue(powers.stream().anyMatch(GildedMoves.Power::isGreat));
            // One sends the group apart while the other calls it together.
            assertFalse(powers.contains(GildedMoves.Power.SEAL) && powers.contains(GildedMoves.Power.BURDEN));
        }
        assertEquals(GildedMoves.ROUNDS.size(), GildedMoves.ROUNDS.stream().map(GildedMoves.Round::powers).distinct().count());
        assertEquals(GildedMoves.Round.of(0), GildedMoves.Round.of(GildedMoves.ROUNDS.size()));
        for (GildedMoves.Power power : GildedMoves.Power.values()) assertTrue(GildedMoves.ROUNDS.stream().anyMatch(round -> round.powers().contains(power)));
        assertEquals("Gilded_Crystal_Spears", GildedMoves.Power.SPEARS.creature());
    }

    /** Nobody finds a place that is never hit, and nobody is hit by two rings at once. */
    @Test
    void theTideGoesThroughTheWholeHall() {
        for (double far = 0.5; far < 22; far += 0.5) {
            int hits = 0;
            for (int ring = 0; ring < 4; ring++) if (GildedMoves.tideRing(middle, ring).hits(0, far)) hits++;
            assertTrue(hits >= 1, "nothing at " + far);
            // At the line itself both can reach a player, because they are wider than a point.
            assertTrue(hits <= 2);
        }
        assertFalse(GildedMoves.tideRing(middle, 2).hits(0, 5));
    }

    @Test
    void theScalesHitOneSideOnly() {
        for (int turn = 0; turn < 8; turn++) {
            Vector line = new Vector(1, 0, 0).rotateAroundY(turn * Math.PI / 4);
            for (double angle = 0.2; angle < 2 * Math.PI; angle += 0.37) {
                double x = Math.cos(angle) * 15, z = Math.sin(angle) * 15;
                if (Math.abs(x * line.getZ() - z * line.getX()) < 1) continue;
                assertNotEquals(hits(GildedMoves.half(middle, line), x, z), hits(GildedMoves.half(middle, line.clone().multiply(-1)), x, z));
            }
        }
    }

    /** Areas are seen from where they begin. */
    private static boolean hits(Blasts.Area area, double x, double z) {
        return area.hits(x - area.place().getX(), z - area.place().getZ());
    }
}
