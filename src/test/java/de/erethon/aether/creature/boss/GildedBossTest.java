package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.BlowWarnings;
import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static de.erethon.aether.creature.boss.GildedMoves.Attack.*;
import static org.junit.jupiter.api.Assertions.*;

class GildedBossTest {

    private static final double SIZE = 1.3;
    private final Location middle = new Location(null, 0, 0, 0);

    @Test
    void theBackhandOnlyReachesWhoeverStandsBehind() {
        Strike backhand = GildedMoves.STATUE.move("backhand").strikes().getFirst();
        assertTrue(backhand.hits(-3, 0));
        assertTrue(backhand.hits(-0.6, 3));
        assertFalse(backhand.hits(-0.3, 3));
        assertFalse(backhand.hits(3, 0));
        assertFalse(backhand.hits(-5, 0));
    }

    @Test
    void noChargedBlowReachesBehindHim() {
        for (BossForm form : List.of(GildedMoves.STATUE, GildedMoves.RIFT)) for (BossMove move : form.moves()) for (Strike strike : move.strikes()) {
            if (strike.shape() == Strike.Shape.SWEEP || strike.shape() == Strike.Shape.LINE) assertFalse(strike.hits(-1.2, 0) || strike.hits(-0.5, 2), move.animation());
        }
        Strike thrust = GildedMoves.STATUE.move("thrust").strikes().getFirst();
        assertTrue(thrust.hits(6, 0.9));
        assertFalse(thrust.hits(3, 1.5));
    }

    /** The mark of a dash lies where the blade ends up, and none appears before the last blow has landed. */
    @Test
    void marksFitTheirBlows() {
        BossMove thrust = GildedMoves.STATUE.move("thrust");
        Strike blade = thrust.strikes().getFirst();
        assertEquals(0.75 * 5, BlowMarks.way(thrust, blade, 0), 1e-9);
        assertEquals(0, BlowMarks.way(thrust, blade, blade.tick()), 1e-9);
        BossMove four = GildedMoves.STATUE.move("four");
        assertEquals(List.of(8, 34, 54, 100), four.strikes().stream().map(strike -> BlowMarks.appears(four, strike)).toList());
        for (Strike strike : four.strikes()) assertTrue(BlowMarks.isMarked(BlowWarnings.CHARGED, four, strike));
        BossMove cleave = GildedMoves.STATUE.move("cleave"), wide = GildedMoves.STATUE.move("wide");
        assertTrue(BlowMarks.isMarked(BlowWarnings.CHARGED, cleave, cleave.strikes().getFirst()));
        assertFalse(BlowMarks.isMarked(BlowWarnings.CHARGED, wide, wide.strikes().getFirst()));
        assertTrue(BlowMarks.isMarked(BlowWarnings.ALL, wide, wide.strikes().getFirst()));
        assertFalse(BlowMarks.isMarked(BlowWarnings.NONE, four, four.strikes().getFirst()));
    }

    /** They start below the players, and there is always room between the skulls. */
    @Test
    void theSkullsNeverOverlap() {
        List<Location> players = List.of(new Location(null, 5, 1, 0), new Location(null, 6, 0, 1), new Location(null, -8, 0, 3));
        for (int seed = 0; seed < 50; seed++) {
            List<Location> places = Blasts.apart(players, middle, 16, 3.5, 5, new Random(seed));
            assertEquals(5, places.size());
            for (Location player : players) {
                assertTrue(places.stream().anyMatch(place -> Blasts.Area.circle(place, 3.5).hits(player.getX() - place.getX(), player.getZ() - place.getZ())));
            }
            for (Location place : places) {
                assertEquals(0, place.getY());
                for (Location other : places) assertTrue(place == other || Math.hypot(place.getX() - other.getX(), place.getZ() - other.getZ()) >= 7);
            }
        }
    }

    @Test
    void theRingClosesBeforeTheBlow() {
        assertTrue(DodgeCue.radius(DodgeCue.TICKS) > 5);
        assertEquals(DodgeCue.radius(0), DodgeCue.radius(6));
        // The last beat is the first moment at which a roll lasts long enough.
        assertEquals(0, DodgeCue.NOW % DodgeCue.BEAT);
        assertTrue(DodgeCue.isNow(DodgeCue.NOW) && !DodgeCue.isNow(DodgeCue.NOW + 1));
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

    /** His own moves only show what his hands do, so none of them hits and none comes by chance. */
    @Test
    void onTheGroundOnlyTheHandsStrike() {
        for (BossMove move : GildedMoves.SUN.moves()) assertTrue(move.strikes().isEmpty(), move.animation());
        for (int i = 0; i < 50; i++) assertNull(new MoveChooser(new Random(i)).choose(GildedMoves.SUN.moves(2), new MoveChooser.Situation(3, true, 4, true, true)));
        for (GildedMoves.Attack attack : GildedMoves.Attack.values()) for (GildedMoves.Side side : GildedMoves.Side.values()) {
            assertEquals(attack.body(side), GildedMoves.SUN.move(attack.body(side)).animation());
        }
        assertEquals("fist_r", GildedMoves.Attack.FIST.body(GildedMoves.Side.RIGHT));
        assertEquals("clap", GildedMoves.Attack.CLAP.body(GildedMoves.Side.LEFT));
    }

    /** Whoever moves in the last moment is safe, and after its blow a hand is stuck long enough to run there. */
    @Test
    void everyBlowOfAHandCommitsAndThenOpens() {
        for (GildedMoves.HandMove move : List.of(GildedMoves.FIST, GildedMoves.SWEEP, GildedMoves.CLAP, GildedMoves.SLAM, GildedMoves.THREE_FIRST.hand(), GildedMoves.THREE_SECOND.hand())) {
            assertTrue(move.lands() - move.follows() >= 10, move.animation());
            assertFalse(move.isOpenAt(move.lands() - 1), move.animation());
            assertTrue(move.isOpenAt(move.lands()), move.animation());
            assertTrue(move.openUntil() - move.openFrom() >= 30, move.animation());
            assertFalse(move.isOpenAt(move.openUntil()), move.animation());
            assertTrue(move.back() < move.ticks(), move.animation());
        }
        for (int frame = 0; frame <= GildedMoves.HAMMER.ticks(); frame++) assertFalse(GildedMoves.HAMMER.isOpenAt(frame));
        assertTrue(GildedMoves.GRIP.isOpenAt(0));
        for (GildedMoves.ThreeMove hand : List.of(GildedMoves.THREE_FIRST, GildedMoves.THREE_SECOND)) assertEquals(12, hand.pounds() - hand.huntsUntil());
        assertFalse(GildedMoves.HandMove.sign("spears").isStrike());
    }

    @Test
    void everyRoundTheHandsCanDoMore() {
        assertEquals(1, GildedMoves.hammersIn(0));
        assertEquals(2, GildedMoves.hammersIn(1));
        assertFalse(GildedMoves.sameTarget(1));
        assertTrue(GildedMoves.sameTarget(2) && GildedMoves.sameTarget(7));
        assertEquals(1, GildedMoves.fistsIn(0));
        assertEquals(2, GildedMoves.fistsIn(1));
        assertEquals(EnumSet.of(FIST, SWEEP, SLAM), seen(0, 2, 2, 500));
        assertEquals(EnumSet.of(FIST, SWEEP), seen(0, 2, 1, 500));
        assertEquals(EnumSet.of(FIST, SWEEP, CLAP), seen(1, 2, 1, 500));
        assertEquals(EnumSet.of(GRAB), seen(0, 2, 1, GildedMoves.GRAB_AT));
        assertEquals(EnumSet.of(THREE), seen(2, 2, 1, GildedMoves.THREE_AT));
        // Both only come once.
        assertNotEquals(GRAB, GildedMoves.Attack.next(0, 2, 1, 100, true, true, null, new Random(1)));
        assertNotEquals(THREE, GildedMoves.Attack.next(2, 2, 1, 100, true, true, null, new Random(1)));
    }

    /** Whatever takes both hands is gone with the first thread. */
    @Test
    void oneHandAloneOnlyStrikesAndSweeps() {
        for (int round = 0; round < 5; round++) assertEquals(EnumSet.of(FIST, SWEEP), seen(round, 1, 4, 100));
    }

    private static EnumSet<GildedMoves.Attack> seen(int round, int up, int crowd, int left) {
        EnumSet<GildedMoves.Attack> seen = EnumSet.noneOf(GildedMoves.Attack.class);
        for (int seed = 0; seed < 300; seed++) seen.add(GildedMoves.Attack.next(round, up, crowd, left, false, false, FIST, new Random(seed * 7919L)));
        return seen;
    }

    @Test
    void theHammerGoesAroundAndSparesWhoeverCarriesASeal() {
        Map<String, Integer> last = new HashMap<>();
        List<String> all = List.of("a", "b", "c"), hunted = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            String next = GildedMoves.nextInTurn(all, player -> last.getOrDefault(player, 0));
            last.put(next, i);
            hunted.add(next);
        }
        assertEquals(List.of("a", "b", "c", "a", "b", "c"), hunted);
        assertEquals("b", GildedMoves.nextInTurn(List.of("b", "c"), player -> last.getOrDefault(player, 0)));
        assertNull(GildedMoves.nextInTurn(List.<String>of(), player -> 0));
    }

    /** Every 10 seconds, or every 12 if only great powers are left, because it has to wait for their sign. */
    @Test
    void theHammerKeepsItsTime() {
        assertEquals(200, GildedMoves.HAMMER_PERIOD);
        assertEquals(List.of(120, 320, 520, 720), hammers(true, true));
        assertEquals(List.of(0, 200, 400, 600), hammers(false, true));
        assertEquals(List.of(44, 284, 524), hammers(true, false));
    }

    private static List<Integer> hammers(boolean great, boolean small) {
        List<Integer> times = new ArrayList<>();
        int since = GildedMoves.HAMMER_PERIOD;
        for (int tick = 0; tick < 740; tick++) {
            since++;
            if (!GildedMoves.isHammerTime(tick % GildedMoves.turnTicks(great, small), great ? GildedMoves.GREAT_TICKS : 0, small, since)) continue;
            times.add(tick);
            since = 0;
        }
        return times;
    }

    /** Both hands show the next great power, so even the second hammer has to be on its way back by then. */
    @Test
    void theHammersAreOverBeforeTheNextGreatPower() {
        int second = GildedHands.HAMMER_GAP + GildedMoves.HAMMER.back();
        assertTrue(second <= GildedMoves.SMALL_TICKS);
        assertTrue(GildedMoves.SIGN_TICKS + second <= GildedMoves.GREAT_TICKS);
    }

    /** With one hand still stuck he already begins with the other one. */
    @Test
    void onTheGroundHeIsReadyBeforeHisHandIsBack() {
        for (String body : List.of("fist_r", "fist_l", "sweep_r", "sweep_l")) {
            int ready = GildedMoves.SUN.move(body).ticks() + GildedMoves.SUN.pause();
            GildedMoves.HandMove hand = body.startsWith("fist") ? GildedMoves.FIST : GildedMoves.SWEEP;
            assertTrue(ready < hand.ticks());
            // The other fist of a double one follows the first, and by then its hand is back.
            assertTrue(ready + GildedHands.FIST_GAP > hand.ticks());
        }
    }

    /** It passes everybody in its ring once, but nobody behind him, right next to him or far away. */
    @Test
    void theSweepGoesAroundHisFront() {
        assertEquals(1, passes(6, 0));
        assertEquals(1, passes(0, 6));
        assertEquals(1, passes(0, -6));
        assertEquals(0, passes(-6, 0));
        assertEquals(0, passes(2, 0));
        assertEquals(0, passes(12, 0));
        // From its own side to the other.
        assertTrue(GildedMoves.sweeps(0, 6, 0, 0.2) && GildedMoves.sweeps(0, -6, 0.8, 1));
    }

    private static int passes(double forward, double aside) {
        boolean met = false;
        for (int frame = GildedMoves.SWEEP.follows() + 1; frame <= GildedMoves.SWEEP.lands(); frame++) {
            met |= GildedMoves.sweeps(forward, aside, GildedMoves.sweepPart(frame - 1), GildedMoves.sweepPart(frame));
        }
        return met ? 1 : 0;
    }

    @Test
    void theClapStaysInTheHall() {
        Vector right = new Vector(-1, 0, 0);
        assertEquals(-1, GildedMoves.across(middle, new Location(null, 1, 0, 1), right).getX(), 1e-9);
        for (double angle = 0; angle < 2 * Math.PI; angle += 0.3) {
            Location wall = new Location(null, Math.cos(angle) * 20, 0, Math.sin(angle) * 20);
            Vector across = GildedMoves.across(middle, wall, right);
            assertTrue(across.dot(right) >= 0);
            for (int side = -1; side <= 1; side += 2) assertTrue(wall.toVector().add(across.clone().multiply(9 * side)).length() < GildedMoves.HALL);
        }
        assertEquals(GildedMoves.HALL - 5, GildedMoves.toWall(middle, new Location(null, 5, 0, 0), new Vector(1, 0, 0)), 1e-9);
        assertEquals(GildedMoves.HALL + 5, GildedMoves.toWall(middle, new Location(null, 5, 0, 0), new Vector(-1, 0, 0)), 1e-9);
        assertEquals(1, GildedMoves.toWall(middle, new Location(null, 40, 0, 0), new Vector(1, 0, 0)), 1e-9);
    }

    @Test
    void everyRoundIsDifferentAndCanBeSolved() {
        for (GildedMoves.Round round : GildedMoves.ROUNDS) {
            assertEquals(GildedMoves.MOST_CRYSTALS, round.powers().size());
            for (int players = 1; players <= 10; players++) {
                List<GildedMoves.Power> powers = round.powersFor(players);
                assertEquals(GildedMoves.crystalsFor(players), powers.stream().distinct().count());
                assertTrue(powers.stream().anyMatch(GildedMoves.Power::isGreat));
                // Both send the players away from where they stand.
                assertFalse(powers.contains(GildedMoves.Power.SEAL) && powers.contains(GildedMoves.Power.BURDEN));
            }
        }
        assertEquals(GildedMoves.ROUNDS.size(), GildedMoves.ROUNDS.stream().map(round -> round.powersFor(1)).distinct().count());
        assertEquals(GildedMoves.ROUNDS.size(), GildedMoves.ROUNDS.stream().map(GildedMoves.Round::powers).distinct().count());
        assertEquals(GildedMoves.Round.of(0), GildedMoves.Round.of(GildedMoves.ROUNDS.size()));
        for (GildedMoves.Power power : GildedMoves.Power.values()) assertTrue(GildedMoves.ROUNDS.stream().anyMatch(round -> round.powers().contains(power)));
        assertEquals("Gilded_Crystal_Spears", GildedMoves.Power.SPEARS.creature());
    }

    @Test
    void largerGroupsHaveMoreCrystals() {
        int[] crystals = {2, 2, 2, 2, 3, 3, 4, 4, 5, 5, 5};
        for (int players = 0; players < crystals.length; players++) assertEquals(crystals[players], GildedMoves.crystalsFor(players), players + " players");
        assertEquals(List.of(GildedMoves.Power.CROSS, GildedMoves.Power.SEAL), GildedMoves.Round.of(0).powersFor(2));
        assertEquals(List.of(GildedMoves.Power.SCALES, GildedMoves.Power.BURDEN, GildedMoves.Power.SPEARS), GildedMoves.Round.of(2).powersFor(4));
    }

    @Test
    void crystalsNeverShareAPlaceAndMoveEveryRound() {
        List<List<Integer>> expected = List.of(List.of(0, 3), List.of(0, 2, 4), List.of(0, 1, 3, 4), List.of(0, 1, 2, 3, 4));
        for (int crystals = GildedMoves.FEWEST_CRYSTALS; crystals <= GildedMoves.MOST_CRYSTALS; crystals++) {
            assertEquals(expected.get(crystals - 2), places(crystals, 0));
            for (int turn = 0; turn < 12; turn++) {
                List<Integer> places = places(crystals, turn);
                assertEquals(crystals, places.stream().distinct().count());
                assertNotEquals(java.util.Set.copyOf(places), java.util.Set.copyOf(places(crystals, turn + 1)));
            }
        }
    }

    private static List<Integer> places(int crystals, int turn) {
        return java.util.stream.IntStream.range(0, crystals).mapToObj(index -> GildedMoves.crystalPlace(index, crystals, turn)).toList();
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
