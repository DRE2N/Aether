package de.erethon.aether.creature.boss;

import net.kyori.adventure.key.Key;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One body of a boss: its model, how it moves and what it can do. Most bosses have one, others change into another.
 * It holds nothing about a running fight, so all bosses of a kind share it.
 */
public final class BossForm {

    private final String model;
    private final Map<String, BossMove> moves = new LinkedHashMap<>();
    private double speed = 1;
    private double distance = 2.8;
    private int pause = 25;
    private float turning = 9;
    private int staggerTicks = 80;
    private @Nullable Key swing;
    private @Nullable Key hit;
    private @Nullable Key sight;
    private int reflection = -1;
    private int blood = 0xB01820;

    private BossForm(String model) {
        this.model = model;
    }

    /** @param model id of a Daedalus model with the animations idle, walk, death, stagger and one for each move */
    public static BossForm of(@NotNull String model, @NotNull BossMove... moves) {
        BossForm form = new BossForm(model);
        for (BossMove move : moves) form.moves.put(move.animation(), move);
        for (BossMove move : moves) {
            for (String next : move.next()) {
                if (!form.moves.containsKey(next)) throw new IllegalArgumentException(model + ": " + move.animation() + " is followed by " + next + ", which does not exist");
            }
        }
        return form;
    }

    /**
     * @param speed    multiplies the movement speed of the creature
     * @param distance how close it walks up to its target, in blocks
     * @param turning  how fast it turns during an attack, in degrees per tick
     */
    public BossForm walks(double speed, double distance, float turning) {
        this.speed = speed;
        this.distance = distance;
        this.turning = turning;
        return this;
    }

    /** Ticks between two attacks that do not belong together. */
    public BossForm pauses(int ticks) {
        this.pause = ticks;
        return this;
    }

    /** How long it kneels after its posture broke, which is the length of the animation. */
    public BossForm staggers(int ticks) {
        this.staggerTicks = ticks;
        return this;
    }

    /** Sounds of every blow and of those that land. */
    public BossForm sounds(@Nullable String swing, @Nullable String hit) {
        this.swing = swing == null ? null : Key.key(swing);
        this.hit = hit == null ? null : Key.key(hit);
        return this;
    }

    /** A screen effect for everybody who fights it, as long as it has this body. */
    public BossForm sight(@Nullable Key effect) {
        this.sight = effect;
        return this;
    }

    /**
     * What this form looks like in the water it fights in, if there is any.
     *
     * @param color what the reflection of the whole place is tinted with
     */
    public BossForm reflects(int color) {
        reflection = color;
        return this;
    }

    /** @param color of what flies off when it is hit */
    public BossForm bleeds(int color) {
        blood = color;
        return this;
    }

    public int blood() {
        return blood;
    }

    /** @return a colour, or -1 for an ordinary reflection */
    public int reflection() {
        return reflection;
    }

    public String model() {
        return model;
    }

    public Collection<BossMove> moves() {
        return moves.values();
    }

    public List<BossMove> moves(int phase) {
        return moves.values().stream().filter(move -> move.isIn(phase)).toList();
    }

    public BossMove move(String animation) {
        BossMove move = moves.get(animation);
        if (move == null) throw new IllegalArgumentException(model + " has no move " + animation);
        return move;
    }

    public double speed() {
        return speed;
    }

    public double distance() {
        return distance;
    }

    public int pause() {
        return pause;
    }

    public float turning() {
        return turning;
    }

    public int staggerTicks() {
        return staggerTicks;
    }

    public @Nullable Key swing() {
        return swing;
    }

    public @Nullable Key hit() {
        return hit;
    }

    public @Nullable Key sight() {
        return sight;
    }
}
