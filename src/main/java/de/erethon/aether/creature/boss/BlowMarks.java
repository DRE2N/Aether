package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.BlowWarnings;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntSupplier;
import java.util.function.Predicate;

/**
 * Marks where the blows of a move are about to land. They turn with the boss for as long as it still aims, so whoever
 * leaves them after that is safe.
 */
final class BlowMarks {

    /** Ticks before a blow at which its mark usually appears. */
    static final int AHEAD = 26;
    /** Blows that take this share of the health of a player count as charged. */
    private static final double HEAVY = 0.45;

    private final BlowWarnings which;
    private final Predicate<Player> viewers;
    private final IntSupplier ahead;
    private final Map<Strike, Telegraph> marks = new HashMap<>();

    /**
     * @param viewers who sees them
     * @param ahead   how many ticks before a blow its mark appears at the earliest
     */
    BlowMarks(@NotNull BlowWarnings which, @NotNull Predicate<Player> viewers, @NotNull IntSupplier ahead) {
        this.which = which;
        this.viewers = viewers;
        this.ahead = ahead;
    }

    static boolean isMarked(BlowWarnings which, BossMove move, Strike strike) {
        return switch (which) {
            case NONE -> false;
            case CHARGED -> move.isCharged() || strike.damage() >= HEAVY;
            case ALL -> true;
        };
    }

    /** @return the frame in which the mark appears, never before the last blow has landed */
    static int appears(BossMove move, Strike strike) {
        return appears(move, strike, AHEAD);
    }

    static int appears(BossMove move, Strike strike, int ahead) {
        int before = move.strikes().stream().mapToInt(Strike::tick).filter(tick -> tick < strike.tick()).max().orElse(0);
        return Math.max(before, strike.tick() - ahead);
    }

    /**
     * To be called in every frame of a move, before its blows.
     *
     * @param feet   where the boss stands
     * @param facing where it looks
     * @param size   how large its model is
     */
    void tick(LivingEntity boss, BossMove move, int frame, Location feet, Vector facing, double size) {
        if (which == BlowWarnings.NONE || !move.isMarked()) return;
        for (Strike strike : move.strikes()) {
            if (frame >= strike.tick()) {
                // It bursts by itself.
                marks.remove(strike);
                continue;
            }
            Telegraph mark = marks.get(strike);
            if (mark == null) {
                if (frame < appears(move, strike, ahead.getAsInt()) || !isMarked(which, move, strike)) continue;
                marks.put(strike, mark(strike, way(move, strike, frame), feet, facing, size)
                        .by(boss).onlyFor(viewers).style(TelegraphStyle.STEEL).charge(strike.tick() - frame).show());
                continue;
            }
            // The mark already lies where a dash ends.
            if (move.dash() != null && frame > move.dash().from()) continue;
            if (strike.shape() != Strike.Shape.CIRCLE && strike.shape() != Strike.Shape.RING) mark.face(strike.shape() == Strike.Shape.BEHIND ? facing.clone().multiply(-1) : facing);
            mark.move(middle(strike, way(move, strike, frame), feet, facing, size));
        }
    }

    /** How far the boss still dashes until the blow, for a model of the normal size. */
    static double way(BossMove move, Strike strike, int frame) {
        BossMove.Dash dash = move.dash();
        return dash == null ? 0 : dash.speed() * Math.max(0, Math.min(dash.to(), strike.tick()) - Math.max(dash.from(), frame));
    }

    private static Telegraph mark(Strike strike, double way, Location feet, Vector facing, double size) {
        Location middle = middle(strike, way, feet, facing, size);
        double reach = strike.reach() * size;
        return switch (strike.shape()) {
            case SWEEP -> Telegraph.cone(middle, reach, strike.size(), facing);
            case BEHIND -> Telegraph.cone(middle, reach, strike.size(), facing.clone().multiply(-1));
            // Whoever stands in its way is run over.
            case LINE -> Telegraph.lane(feet, facing, reach + way * size, strike.size() * size);
            case CIRCLE -> Telegraph.circle(middle, reach);
            case RING -> Telegraph.circle(middle, reach).inner(strike.size() * size);
        };
    }

    private static Location middle(Strike strike, double way, Location feet, Vector facing, double size) {
        double ahead = switch (strike.shape()) {
            case SWEEP, BEHIND, RING -> way;
            case LINE -> (strike.reach() + way) / 2;
            case CIRCLE -> strike.ahead() + way;
        };
        return feet.clone().add(facing.clone().multiply(ahead * size));
    }

    /** The blows do not come any more. */
    void clear() {
        marks.values().forEach(Telegraph::close);
        marks.clear();
    }
}
