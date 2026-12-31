package de.erethon.aether.creature.boss;

import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static de.erethon.aether.creature.boss.StrixPorcelainMoves.*;
import static org.junit.jupiter.api.Assertions.*;

class StrixPorcelainTest {

    private static final List<BossForm> GUARDIANS = List.of(BAILIFF, FIGURINE);
    private static final List<BossForm> GLADIATORS = List.of(MURMILLO, RETIARIUS);
    /** They are drawn larger than their models. */
    private static final double GLADIATOR_SIZE = 1.2;
    private static final int LONGEST_MARK = 34;
    private static final int SHORTEST_ESCAPE = 10;
    /** A roll keeps somebody safe for that long, and nobody presses the key at once. */
    private static final int REACTION = 10;

    private static List<BossMove> attacks(List<BossForm> forms) {
        return forms.stream().flatMap(form -> form.moves().stream()).filter(move -> !move.strikes().isEmpty()).toList();
    }

    /** Frame from which on the area does not follow anybody any more. */
    private static int stops(BossMove move) {
        return IntStream.range(0, move.ticks()).filter(move::turnsAt).max().orElse(-1) + 1;
    }

    @Test
    void noMarkLiesStillForLong() {
        for (List<BossForm> forms : List.of(GUARDIANS, GLADIATORS)) {
            for (BossMove move : attacks(forms)) {
                for (Strike strike : move.strikes()) {
                    int still = strike.tick() - Math.max(stops(move), BlowMarks.appears(move, strike));
                    assertTrue(still <= LONGEST_MARK && still >= SHORTEST_ESCAPE, move.animation() + " lies still for " + still);
                }
            }
        }
    }

    @Test
    void gladiatorsDoNotReachOverTheirWalls() {
        for (BossMove move : attacks(GLADIATORS)) {
            for (Strike strike : move.strikes()) {
                double reach = strike.reach() + (strike.shape() == Strike.Shape.CIRCLE ? strike.ahead() : 0) + BlowMarks.way(move, strike, 0);
                assertTrue(reach * GLADIATOR_SIZE <= 8, move.animation() + " reaches " + reach * GLADIATOR_SIZE);
            }
        }
    }

    @Test
    void theShieldOnlyCoversHisFront() {
        Vector south = new Vector(0, 0, 1);
        assertTrue(isCovered(south, 0, 3));
        assertTrue(isCovered(south, 3, 1));
        assertFalse(isCovered(south, 3, 0));
        assertFalse(isCovered(south, 0, -2));
        // And behind him the slash that follows does not land either.
        assertFalse(MURMILLO.move("guard").strikes().getLast().hits(-2, 0));
    }

    @Test
    void theNetPassesOverWhoeverIsClose() {
        Strike net = RETIARIUS.move("whirl").strikes().getFirst();
        assertFalse(net.hits(1.2, 1));
        assertTrue(net.hits(-3, 0));
        assertFalse(net.hits(0, 6.2));
        // Two bodies side by side are closer to each other than that.
        assertTrue(NET_SAFE * GLADIATOR_SIZE > 0.7 + 0.3);
    }

    @Test
    void whoeverTheNetHoldsCanStillRollOutOfTheThrust() {
        int thrust = NET_TICKS + LONG_THRUST_AT;
        int free = NET_AT + HOLD_TICKS;
        assertTrue(thrust - free >= REACTION, "only " + (thrust - free));
        BossMove net = RETIARIUS.move("net");
        assertEquals(NET_TICKS, net.chainFrom() + 1);
        assertTrue(NET_AHEAD <= RETIARIUS.move("thrust").far());
    }

    @Test
    void guardiansNeverHitTogether() {
        StrixPorcelainPace fist = StrixPorcelainPace.of(BAILIFF.move("fist")).at(100);
        assertEquals(new StrixPorcelainPace(128, 128), fist);
        assertTrue(fist.clashes(new StrixPorcelainPace(139, 145)));
        assertFalse(fist.clashes(new StrixPorcelainPace(140, 145)));
        assertTrue(fist.clashes(new StrixPorcelainPace(100, 117)));
        assertFalse(fist.clashes(new StrixPorcelainPace(100, 116)));
        // He runs into people long before the end of his charge.
        assertEquals(new StrixPorcelainPace(24, 40), StrixPorcelainPace.of(BAILIFF.move("charge")));
        assertNull(StrixPorcelainPace.of(BAILIFF.move("break")));
        assertEquals(new StrixPorcelainPace(23, 41), StrixPorcelainPace.of(BAILIFF.moves(), 0));
    }

    /** The other one waits, but never for longer than a hit takes. */
    @Test
    void waitingForTheOtherOneEnds() {
        for (BossForm first : GUARDIANS) {
            BossForm second = first == BAILIFF ? FIGURINE : BAILIFF;
            for (BossMove move : attacks(List.of(first))) {
                StrixPorcelainPace pace = StrixPorcelainPace.of(move).at(0);
                assertFalse(StrixPorcelainPace.of(second.moves(), move.ticks()).clashes(pace), move.animation());
            }
        }
    }

    @Test
    void piecesBreakOffOneAfterTheOther() {
        assertFalse(isLost("break1_arm", 0));
        assertTrue(isLost("break1_arm", 1));
        assertFalse(isLost("break2_head", 1));
        assertTrue(isLost("break2_head", 2));
        assertTrue(isLost("break1_arm", 2));
        assertFalse(isLost("arm_l", 2));
    }
}
