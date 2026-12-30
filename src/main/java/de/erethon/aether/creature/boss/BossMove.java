package de.erethon.aether.creature.boss;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * An attack of a boss: an animation of its model, when that hits, and when the boss likes to use it. The first values
 * are enough for a simple attack, everything else is optional.
 */
public final class BossMove {

    public enum Purpose {
        ANY,
        /** Somebody close stands behind it. */
        BEHIND,
        /** Several stand around it. */
        CROWD,
        /** Somebody drinks, eats or draws a bow. */
        PUNISH,
        /** It stands at a wall. */
        CORNERED
    }

    /** Frames in which the boss turns towards its target once more. */
    private record Aim(int from, int until) {
    }

    /** @param speed blocks per tick towards the front, from one frame to another */
    public record Dash(int from, int to, double speed) {
    }

    private final String animation;
    private final int ticks;
    private final double near;
    private final double far;
    private final int turnUntil;
    private final List<Strike> strikes;
    private double weight = 2;
    private Purpose purpose = Purpose.ANY;
    private boolean onlyThen;
    private final List<Aim> aims = new ArrayList<>();
    private int rest;
    private boolean homewards;
    private int chainFrom;
    private List<String> next = List.of();
    private @Nullable Dash dash;
    private boolean tramples;
    private boolean charged;
    private boolean opening;
    private boolean marked = true;
    private int firstPhase;
    private int lastPhase = Integer.MAX_VALUE;

    private BossMove(String animation, int ticks, double near, double far, int turnUntil, List<Strike> strikes) {
        this.animation = animation;
        this.ticks = ticks;
        this.near = near;
        this.far = far;
        this.turnUntil = turnUntil;
        this.strikes = strikes;
        this.chainFrom = ticks;
    }

    /**
     * @param ticks     length of the animation
     * @param near      closest distance to the target at which it makes sense, in blocks
     * @param far       farthest distance
     * @param turnUntil the boss keeps turning towards its target until this frame. After that whoever moves is safe.
     *                  See {@link #aims} for moves in which it turns again.
     */
    public static BossMove of(String animation, int ticks, double near, double far, int turnUntil, Strike... strikes) {
        return new BossMove(animation, ticks, near, far, turnUntil, List.of(strikes));
    }

    /** How often it comes compared with the others. 2 is usual, and 0 leaves it to {@link #then} and the boss itself. */
    public BossMove often(double weight) {
        this.weight = weight;
        return this;
    }

    /** What it is especially good against. */
    public BossMove against(Purpose purpose) {
        this.purpose = purpose;
        return this;
    }

    /** The same, but it never comes without that, and then from any distance. */
    public BossMove only(Purpose purpose) {
        this.purpose = purpose;
        this.onlyThen = true;
        return this;
    }

    /** For a move with several blows: it turns towards its target again between these frames. */
    public BossMove aims(int from, int until) {
        aims.add(new Aim(from, until));
        return this;
    }

    /** At least that many ticks from its beginning until it can come again. */
    public BossMove rests(int ticks) {
        this.rest = ticks;
        return this;
    }

    /** It turns to where the fight began instead of its target. */
    public BossMove homewards() {
        this.homewards = true;
        return this;
    }

    /** One of these moves can follow from that frame on without a pause. */
    public BossMove then(int from, String... next) {
        this.chainFrom = from;
        this.next = List.of(next);
        return this;
    }

    public BossMove dash(int from, int to, double speed) {
        this.dash = new Dash(from, to, speed);
        return this;
    }

    /** Whoever it runs into during its dash takes the next blow at once, and is not hit again when that lands. */
    public BossMove tramples() {
        this.tramples = true;
        return this;
    }

    /** All of its blows count as charged, see {@link de.erethon.aether.combat.BlowWarnings}. Heavy ones always do. */
    public BossMove charged() {
        this.charged = true;
        return this;
    }

    /** The boss shows by itself where it lands, for example because the area has a way of its own. */
    public BossMove unmarked() {
        this.marked = false;
        return this;
    }

    /** It cannot defend itself during all of it, for example because it has to get up. */
    public BossMove opening() {
        this.opening = true;
        return this;
    }

    /** Only in these phases of the fight, the first of which is 0. */
    public BossMove phases(int first, int last) {
        this.firstPhase = first;
        this.lastPhase = last;
        return this;
    }

    public String animation() {
        return animation;
    }

    public int ticks() {
        return ticks;
    }

    public double near() {
        return near;
    }

    public double far() {
        return far;
    }

    /** @return whether it still follows its target in that frame */
    public boolean turnsAt(int frame) {
        return frame < turnUntil || aims.stream().anyMatch(aim -> frame >= aim.from && frame < aim.until);
    }

    public List<Strike> strikes() {
        return strikes;
    }

    public double weight() {
        return weight;
    }

    public Purpose purpose() {
        return purpose;
    }

    public boolean isOnlyThen() {
        return onlyThen;
    }

    public int rest() {
        return rest;
    }

    public boolean isHomewards() {
        return homewards;
    }

    public int chainFrom() {
        return chainFrom;
    }

    public List<String> next() {
        return next;
    }

    public @Nullable Dash dash() {
        return dash;
    }

    public boolean isTrampling() {
        return tramples;
    }

    public boolean isCharged() {
        return charged;
    }

    public boolean isMarked() {
        return marked;
    }

    public boolean isIn(int phase) {
        return phase >= firstPhase && phase <= lastPhase;
    }

    /** @return whether its last blow has landed, so that it cannot defend itself */
    public boolean isOpenAt(int frame) {
        return opening || !strikes.isEmpty() && frame > strikes.getLast().tick() + 2;
    }
}
