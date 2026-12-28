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

    @Test
    void everyRoundHasThreeDifferentPowers() {
        for (int round = 0; round < 6; round++) {
            for (boolean helpers : new boolean[]{true, false}) {
                List<GildedMoves.Power> powers = GildedMoves.Round.of(round).powers(helpers);
                assertEquals(3, powers.stream().distinct().count());
                assertEquals(helpers, powers.contains(GildedMoves.Power.BROOD));
            }
        }
        assertEquals("Gilded_Crystal_Spears", GildedMoves.Power.SPEARS.creature());
    }
}
