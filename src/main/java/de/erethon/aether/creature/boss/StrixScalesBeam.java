package de.erethon.aether.creature.boss;

import de.erethon.spellbook.spells.vfx.ModelProp;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.Material;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/**
 * The great scales of the court with the weights on them. The model looks to the south, so its left pan hangs in the west,
 * above the dark place in the floor. All measures belong to the model.
 */
final class StrixScalesBeam {

    static final double SIZE = 2.2;
    /** Ticks from one position to the next. */
    static final int SWING_TICKS = 12;
    private static final int DROP_TICKS = 10;
    private static final double UNIT = SIZE / 16;
    private static final double PIVOT = 66;
    private static final double ARM = 50;
    private static final double TILT = 14;
    private static final double PAN_DOWN = -42;
    private static final double SPOT = 9.75;
    /** The quarters of a pan between its chains. Further weights stand on top of these, and no chain is in the way there. */
    private static final double[][] SPOTS = {{1, -1}, {-1, 1}, {-1, -1}, {1, 1}};
    /** Height of a weight by its pips. */
    private static final double[] TALL = {0, 12.5, 14.5, 16.5, 19};
    /** The weight whose value nobody can read. */
    private static final String VEILED = "strix_weight_veiled";
    private static final int UNVEIL_TICKS = 14;
    /** From this tick on nothing is to be seen below the cloth. */
    private static final int UNVEILED = 8;
    /** Share of the way at a tick of the animation. Linear in between. */
    private static final double[][] SWING = {{0, 0}, {2, 0.22}, {4, 0.72}, {6, 1.16}, {8, 0.95}, {10, 1.02}, {11, 1}, {12, 1}};

    private static final class Piece {
        private final StrixScalesPuzzle.Weight weight;
        private final int spot;
        /** What the weights below it add up to. */
        private final double up;
        private @Nullable ModelProp model;
        private boolean veiled;

        private Piece(StrixScalesPuzzle.Weight weight, int spot, double up) {
            this.weight = weight;
            this.spot = spot;
            this.up = up;
        }
    }

    private final Location foot;
    private final BiFunction<String, Location, ModelProp> models;
    private final @Nullable ModelProp scales;
    private final List<Piece> pieces = new ArrayList<>();
    /** The side that is down: -1 left, 1 right, 0 neither. */
    private int from;
    private int to;
    private int swinging = SWING_TICKS;
    private double shown;

    /** @param models shows a model in the size of the scales at a place, or gives null if there is none */
    StrixScalesBeam(@NotNull Location foot, @NotNull BiFunction<String, Location, ModelProp> models) {
        this.foot = foot.clone();
        this.foot.setRotation(0, 0);
        this.models = models;
        scales = models.apply("strix_scale", this.foot);
        if (scales != null) scales.pose("level");
    }

    int difference() {
        return pieces.stream().mapToInt(piece -> piece.weight.difference()).sum();
    }

    /** What lies on a pan. */
    int load(boolean left) {
        return pieces.stream().filter(piece -> piece.weight.left() == left).mapToInt(piece -> piece.weight.pips()).sum();
    }

    /** @param veiled whether nobody can see what it weighs until {@link #unveil} */
    void drop(@NotNull StrixScalesPuzzle.Weight weight, boolean veiled) {
        List<Piece> pan = pieces.stream().filter(piece -> piece.weight.left() == weight.left()).toList();
        int spot = pan.size() % SPOTS.length;
        double up = pan.stream().filter(piece -> piece.spot == spot).mapToDouble(StrixScalesBeam::tall).sum();
        Piece piece = new Piece(weight, spot, up);
        piece.veiled = veiled;
        piece.model = models.apply(veiled ? VEILED : model(weight), place(piece));
        if (piece.model != null) piece.model.play("drop", DROP_TICKS, "idle");
        pieces.add(piece);
    }

    private static String model(StrixScalesPuzzle.Weight weight) {
        return "strix_weight_" + weight.pips();
    }

    private static double tall(Piece piece) {
        // The cloth always lies over a weight of the same size.
        return piece.veiled ? TALL[3] : TALL[piece.weight.pips()];
    }

    /**
     * The cloth flies off, and everybody sees what was below it.
     *
     * @param later does something after that many ticks
     */
    void unveil(@NotNull BiConsumer<Integer, Runnable> later) {
        for (Piece piece : pieces) {
            if (!piece.veiled) continue;
            piece.veiled = false;
            ModelProp cloth = piece.model;
            if (cloth != null) cloth.play("unveil", UNVEIL_TICKS, "idle");
            later.accept(UNVEILED, () -> {
                piece.model = models.apply(model(piece.weight), place(piece));
                if (piece.model != null) piece.model.pose("idle");
            });
            later.accept(UNVEIL_TICKS - 1, () -> {
                if (cloth != null) cloth.remove();
            });
        }
    }

    void empty(@NotNull LivingEntity her) {
        for (Piece piece : pieces) {
            StrixPorcelainShards.dust(her, place(piece).add(0, 0.8, 0), 25, 0.5);
            if (piece.model != null) piece.model.remove();
        }
        pieces.clear();
    }

    /**
     * To be called every tick.
     *
     * @param heavy the side that weighs more: -1 left, 1 right, 0 neither
     */
    void tick(int heavy) {
        if (swinging < SWING_TICKS) swinging++;
        else if (to != heavy) swing(to == 0 ? heavy : 0);
        double angle = angle();
        if (angle == shown) return;
        shown = angle;
        for (Piece piece : pieces) if (piece.model != null) piece.model.move(place(piece));
    }

    /** From one side to the other it always comes past the middle. */
    private void swing(int next) {
        from = to;
        to = next;
        swinging = 0;
        String move = next == 0 ? "to_level_from_" + name(from) : "to_" + name(next);
        if (scales != null) scales.play(move, SWING_TICKS, next == 0 ? "level" : name(next));
    }

    private static String name(int side) {
        return side < 0 ? "left" : "right";
    }

    /** Negative while the left side is down. */
    private double angle() {
        return TILT * (from + (to - from) * swung(swinging));
    }

    static double swung(int tick) {
        for (int i = 1; i < SWING.length; i++) {
            if (tick > SWING[i][0]) continue;
            double share = (tick - SWING[i - 1][0]) / (SWING[i][0] - SWING[i - 1][0]);
            return SWING[i - 1][1] + share * (SWING[i][1] - SWING[i - 1][1]);
        }
        return 1;
    }

    /** Where the floor of a pan is right now. */
    @NotNull Location place(boolean left) {
        return foot.clone().add(spot(left, 0, 0, angle()));
    }

    private Location place(Piece piece) {
        return foot.clone().add(spot(piece.weight.left(), piece.spot, piece.up, angle()));
    }

    /**
     * The front of the model is its north, but it looks to the south.
     *
     * @param up above the floor of the pan, in units of the model
     */
    static @NotNull Vector spot(boolean left, int spot, double up, double angle) {
        int side = left ? 1 : -1;
        double a = Math.toRadians(angle);
        double x = side * ARM * Math.cos(a) + SPOTS[spot][0] * SPOT;
        double y = PIVOT + side * ARM * Math.sin(a) + PAN_DOWN + up;
        double z = SPOTS[spot][1] * SPOT;
        return new Vector(-x, y, -z).multiply(UNIT);
    }

    @NotNull Location top() {
        return foot.clone().add(0, PIVOT * UNIT, 0);
    }

    /** What the scales stand on, so that nobody bumps into a pan. */
    static @NotNull Material plinth(int x, int z, int reach) {
        return Math.abs(x) == reach || Math.abs(z) == reach ? Material.SMOOTH_QUARTZ : Material.POLISHED_DEEPSLATE;
    }
}
