package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.StrixSettings;
import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class StrixBossTest {

    private static final int LONGEST_STILL = 34;
    private final Location middle = new Location(null, 0, 0, 0);

    @Test
    void whoeverTurnsAwayIsSafe() {
        Vector north = new Vector(0, 0, -1);
        assertTrue(StrixGaze.isCaught(north, north.clone().multiply(20), 55));
        assertTrue(StrixGaze.isCaught(north, north.clone().rotateAroundY(Math.toRadians(50)), 55));
        assertFalse(StrixGaze.isCaught(north, north.clone().rotateAroundY(Math.toRadians(60)), 55));
        assertFalse(StrixGaze.isCaught(north, new Vector(0, 0, 1), 55));
        // Looking at the ground helps as well, if her head is high enough above it.
        assertFalse(StrixGaze.isCaught(new Vector(0, -1, -0.2), new Vector(0, 3, -8), 55));
    }

    @Test
    void feathersOnlyHitWhoeverIsStillPorcelain() {
        assertEquals(List.of(15, 30, 45), StrixGaze.feathers(60));
        for (int ticks = 10; ticks <= 100; ticks++) assertTrue(StrixGaze.feathers(ticks).getLast() < ticks);
        // Her head warns before the tone does.
        assertTrue(StrixSettings.of(null).gaze().warningTicks() < StrixGaze.TICKS);
    }

    /** A jump of a player, tick by tick, without any skill. */
    @Test
    void aJumpLeadsOverARing() {
        double up = 0, speed = 0.42;
        int over = 0;
        for (int tick = 0; tick < 20 && up >= 0; tick++) {
            up += speed;
            speed = (speed - 0.08) * 0.98;
            if (StrixFinale.isOver(up)) over++;
        }
        assertTrue(over >= 8, "only " + over);
        assertFalse(StrixFinale.isOver(0));
    }

    /** Not every class has a skill that carries it out of there, and the rolls may be used up. */
    @Test
    void whoeverKeepsRunningGetsOutOfTheSentence() {
        double sprint = 0.28;
        assertTrue(StrixSentence.STAYS * sprint > StrixSentence.RADIUS + 2 * sprint, "too large");
        assertTrue(8 * sprint < StrixSentence.RADIUS, "nobody has to hurry");
    }

    @Test
    void anglesGoClockwiseFromTheNorth() {
        Location east = StrixHalls.at(middle, 90, 17);
        assertEquals(17, east.getX(), 1e-9);
        assertEquals(0, east.getZ(), 1e-9);
        for (int angle : StrixHalls.NICHES) {
            Location niche = StrixHalls.at(middle, angle, StrixHalls.NICHE_RADIUS);
            double yaw = Math.toRadians(niche.getYaw());
            Vector looks = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
            assertEquals(1, looks.dot(middle.toVector().subtract(niche.toVector()).normalize()), 1e-6, "niche " + angle);
        }
    }

    @Test
    void everyDiveCrossesTheHallThroughItsTarget() {
        Random random = new Random(3);
        for (int i = 0; i < 5000; i++) {
            Location target = StrixHalls.at(middle, random.nextDouble(360), random.nextDouble(StrixHalls.RADIUS));
            Vector way = StrixMoves.diveWay(middle, target, random.nextDouble(-1, 1));
            assertEquals(1, way.length(), 1e-6);
            List<Location> path = StrixMoves.dive(middle, target, way, 19);
            assertEquals(38, path.getFirst().toVector().distance(path.getLast().toVector()), 1e-6);
            Vector there = target.toVector().subtract(path.getFirst().toVector());
            assertEquals(0, there.clone().subtract(way.clone().multiply(there.dot(way))).length(), 1e-6);
            Location closest = StrixMoves.between(path.getFirst(), path.getLast(), 0.5, 0);
            assertTrue(closest.toVector().length() <= StrixMoves.DIVE_ASIDE + 1e-6, "beside the hall: " + closest);
        }
    }

    /** Long announcements may not lie on the ground, or everybody just walks out of them. */
    @Test
    void noMarkLiesStillForLong() {
        for (BossMove move : StrixMoves.OWL.moves()) {
            for (Strike strike : move.strikes()) {
                int still = move.isMarked() ? strike.tick() - Math.max(BlowMarks.appears(move, strike), 0) : StrixMoves.POUNCE_AT - StrixMoves.POUNCE_FOLLOWS;
                assertTrue(still <= LONGEST_STILL && still >= 10, move.animation() + " " + still);
                assertTrue(strike.tick() < move.ticks(), move.animation());
            }
        }
        assertTrue(StrixSentence.STAYS >= 10 && StrixSentence.STAYS <= 14);
        assertTrue(StrixDive.STAYS >= 10 && StrixDive.STAYS <= 14);
        assertTrue(Rain.WARNING <= LONGEST_STILL);
        int begins = StrixMoves.BEAM_FROM - StrixMoves.BEAM_AIMS;
        assertTrue(begins >= 10 && begins <= LONGEST_STILL);
        assertTrue(StrixFinale.DARK_AHEAD <= BlowMarks.AHEAD);
    }

    @Test
    void herBeamReachesEverybodyOnce() {
        // To the south she looks along z, and clockwise it goes on to the west.
        assertEquals(0, StrixBeam.arrives(0, 8, 0, 1, 0));
        int west = StrixBeam.arrives(-8, 0, 0, 1, 0), east = StrixBeam.arrives(8, 0, 0, 1, 0);
        assertEquals(StrixBeam.TURNS / 4.0, west, 2);
        assertEquals(StrixBeam.TURNS * 3 / 4.0, east, 2);
        assertEquals(west, StrixBeam.arrives(8, 0, 0, -1, 0));
        assertEquals(west - 5, StrixBeam.arrives(-8, 0, 0, 1, 5));
        assertEquals(west + 10, StrixBeam.arrives(-8, 0, 0, 1, -10));
        assertEquals(0, StrixBeam.arrives(-8, 0, 0, 1, west));
        assertEquals(0, StrixBeam.arrives(-StrixBeam.LENGTH - 1, 0, 0, 1, 0));
    }

    @Test
    void theRingOfHerWingsIsSafeCloseToHer() {
        List<Strike> whirl = StrixMoves.OWL.move("whirl").strikes();
        Strike circle = whirl.getFirst(), ring = whirl.getLast();
        for (double away = 0; away < 12; away += 0.25) {
            assertTrue(!circle.hits(away, 0) || !ring.hits(away, 0) || Math.abs(away - ring.size()) < 0.5, "no way out at " + away);
        }
        assertTrue(ring.hits(0, -8));
        assertFalse(ring.hits(3, 3));
    }

    @Test
    void whoStandsAtHerSideIsNeitherInFrontNorBehind() {
        Vector south = new Vector(0, 0, 1);
        assertTrue(StrixFinale.isBeside(south, new Vector(3, 0, 0)));
        assertTrue(StrixFinale.isBeside(south, new Vector(-3, 1, 1)));
        assertFalse(StrixFinale.isBeside(south, new Vector(1, 0, 3)));
        assertFalse(StrixFinale.isBeside(south, new Vector(-1, 0, -3)));
        assertFalse(StrixFinale.isBeside(south, new Vector()));
    }

    @Test
    void theRainCanBeWalkedOutOf() {
        // Somebody who walks, in blocks per tick, with their shoulders.
        assertTrue((Rain.RADIUS + 0.3) / 0.2 + 10 < Rain.WARNING);
        assertEquals(Rain.COUNT, java.util.stream.IntStream.range(-5, 200).filter(tick -> Rain.number(tick) >= 0).count());
    }

    /** What comes at its own time must not be over later than the next one is allowed to begin. */
    @Test
    void herRayIsGoneBeforeSheGazes() {
        assertTrue(StrixMoves.BEAM_UNTIL <= StrixFinale.APART);
    }

    @Test
    void ringsReachTheWallBeforeTheVerdictIsOver() {
        assertTrue(StrixMoves.RINGS * StrixMoves.RING >= StrixHalls.RADIUS);
        int last = StrixMoves.ringAt(StrixMoves.HAMMER.size() - 1, StrixMoves.RINGS - 1);
        // Its mark comes from a frame of the animation.
        assertTrue(last - StrixFinale.DARK_AHEAD < StrixMoves.OWL.move("verdict").ticks());
    }

    @Test
    void feathersLeaveRoomBetweenThem() {
        List<Vector> ways = StrixMoves.fan(new Vector(0, 0, 1));
        assertEquals(StrixMoves.FAN_LANES, ways.size());
        assertEquals(1, ways.get(StrixMoves.FAN_LANES / 2).getZ(), 1e-9);
        double apart = 2 * 6 * Math.sin(Math.toRadians(StrixMoves.FAN_GAP / 2));
        assertTrue(apart > StrixMoves.FAN_WIDTH + 0.6, "only " + apart);
    }

    @Test
    void sheOnlyLosesWhatBelongsToTheHall() {
        List<String> bones = List.of("folio", "chain", "gavel", "laurel", "guard_r", "guard_l", "shard", "head", "body");
        assertEquals(List.of("folio", "chain"), bones.stream().filter(bone -> StrixMoves.isInsignia(bone, StrixHalls.LIBRARY)).toList());
        assertEquals(List.of("gavel"), bones.stream().filter(bone -> StrixMoves.isInsignia(bone, StrixHalls.COURT)).toList());
        assertEquals(List.of("laurel", "guard_r", "guard_l"), bones.stream().filter(bone -> StrixMoves.isInsignia(bone, StrixHalls.ARENA)).toList());
    }

    @Test
    void aTrialThatBeginsAgainCostsHerNothingTwice() {
        StrixProgress progress = new StrixProgress();
        progress.wound(0.05);
        progress.wound(0.05);
        assertEquals(0.9, progress.health(), 1e-9);
        progress.reach(StrixHalls.LIBRARY, StrixProgress.Step.TRIAL);
        assertEquals(1, progress.health(), 1e-9);
        progress.wound(0.05);
        progress.judge(true);
        progress.reach(StrixHalls.LIBRARY, StrixProgress.Step.GUARDIANS);
        assertEquals(0.95, progress.health(), 1e-9);
        assertTrue(progress.isPassed(StrixHalls.LIBRARY));
        assertFalse(progress.isLost(StrixHalls.COURT));
        assertEquals(0.55, StrixProgress.after(true, 0.15).health(), 1e-9);
        assertEquals(1, StrixProgress.after(false, 0.15).health(), 1e-9);
    }

    @Test
    void sheOnlyBlinksWhenTheEffectBegins() {
        assertEquals(0, 24000 % StrixBlink.PERIOD);
        assertTrue(StrixBlink.TICKS < StrixBlink.PERIOD);
        assertTrue(StrixBlink.canBegin(120));
        assertFalse(StrixBlink.canBegin(121));
    }

    @Test
    void nobodyIsLeftOverFromATrialThatWasNotJudged() {
        StrixProgress progress = StrixProgress.after(true, 0.15);
        progress.reach(StrixHalls.ARENA, StrixProgress.Step.TRIAL);
        progress.survivors().add(new StrixProgress.Survivor("Strix_Murmillo", 0.08, 0.02));
        progress.beginAgain();
        assertTrue(progress.survivors().isEmpty());
        // Once it is judged they come back in every attempt at the finale.
        progress.survivors().add(new StrixProgress.Survivor("Strix_Murmillo", 0.08, 0.02));
        progress.judge(false);
        progress.reach(StrixHalls.ARENA, StrixProgress.Step.FINALE);
        progress.beginAgain();
        assertEquals(1, progress.survivors().size());
    }
}
