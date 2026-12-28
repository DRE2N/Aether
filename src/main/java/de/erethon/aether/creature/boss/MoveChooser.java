package de.erethon.aether.creature.boss;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.random.RandomGenerator;

/** Picks the attack that fits what the players do. It still rolls dice, but the situation loads them. */
public final class MoveChooser {

    /** How much more likely a move becomes when the situation is made for it. */
    private static final double FITTING = 5;
    /** Without its situation it is only a surprise now and then. */
    private static final double UNFITTING = 0.35;
    private static final double REPEATED = 0.15;

    /**
     * @param distance  to the target, in blocks
     * @param behind    whether somebody close stands behind the boss
     * @param crowd     how many stand close to it
     * @param defenceless whether the target drinks, eats or draws a bow
     * @param cornered  whether the boss stands at a wall
     */
    public record Situation(double distance, boolean behind, int crowd, boolean defenceless, boolean cornered) {
    }

    private final RandomGenerator random;
    private String last = "";

    public MoveChooser(RandomGenerator random) {
        this.random = random;
    }

    /** @return null if nothing reaches the target, so the boss has to walk */
    public @Nullable BossMove choose(Collection<BossMove> moves, Situation situation) {
        List<BossMove> possible = new ArrayList<>();
        double sum = 0;
        for (BossMove move : moves) {
            if (weight(move, situation) <= 0) continue;
            possible.add(move);
            sum += weight(move, situation);
        }
        double roll = random.nextDouble() * sum;
        for (BossMove move : possible) {
            roll -= weight(move, situation);
            if (roll > 0) continue;
            last = move.animation();
            return move;
        }
        return null;
    }

    private double weight(BossMove move, Situation situation) {
        boolean fits = switch (move.purpose()) {
            case ANY -> false;
            case BEHIND -> situation.behind();
            case CROWD -> situation.crowd() >= 3;
            case PUNISH -> situation.defenceless();
            case CORNERED -> situation.cornered();
        };
        if (move.isOnlyThen() && !fits) return 0;
        // Who stands behind it is close, no matter where its target is.
        boolean around = fits && move.purpose() != BossMove.Purpose.PUNISH;
        if (!around && (situation.distance() < move.near() || situation.distance() > move.far())) return 0;
        double weight = move.weight() * (move.purpose() == BossMove.Purpose.ANY ? 1 : fits ? FITTING : UNFITTING);
        return move.animation().equals(last) ? weight * REPEATED : weight;
    }
}
