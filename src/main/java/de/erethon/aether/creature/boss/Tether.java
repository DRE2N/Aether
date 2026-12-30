package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** A thread of two twisted strands between two bodies. It can hang loose, be pulled tight and snap. */
public final class Tether {

    private static final int SEGMENTS = 14;
    private static final Material[] RED = {Material.RED_CONCRETE, Material.RED_NETHER_BRICKS};
    private static final Material[] MAGENTA = {Material.MAGENTA_CONCRETE, Material.PURPLE_CONCRETE};
    private static final Material[] GOLD = {Material.GOLD_BLOCK, Material.YELLOW_CONCRETE};
    private static final double TWIST = Math.PI / 3;
    private static final double STRAND_DISTANCE = 0.03;
    private static final float LOOSE_WIDTH = 0.05f;
    private static final float TIGHT_WIDTH = 0.075f;
    private static final int STEP_TICKS = 2;
    private static final int SNAP_TICKS = 10;

    private final Material[] strands;
    private final List<BlockDisplay> pieces = new ArrayList<>();
    private @Nullable Location anchor;
    private Vector from = new Vector();
    private Vector to = new Vector();
    private double slack;
    private boolean tight;
    private int age;
    /** Age at which it snaps, or 0 if only somebody else decides that. */
    private int lasts;
    /** Ticks since it has snapped, or -1. */
    private int snapped = -1;

    public Tether() {
        this(RED);
    }

    private Tether(Material[] strands) {
        this.strands = strands;
    }

    /** A thread of the magic of a necromancer. */
    static Tether magic() {
        return new Tether(MAGENTA);
    }

    static Tether gold() {
        return new Tether(GOLD);
    }

    /**
     * Keeps it between two places. To be called every tick.
     *
     * @param slack how far its middle swings out, in blocks
     * @param tight whether somebody pulls on it, which makes it thicker and lets it tremble
     */
    public void hold(@NotNull Location from, @NotNull Location to, double slack, boolean tight) {
        if (snapped >= 0) close();
        if (anchor != null && anchor.getWorld() != from.getWorld()) close();
        this.from = from.toVector();
        this.to = to.toVector();
        this.slack = slack;
        this.tight = tight;
        if (pieces.isEmpty()) spawn(from);
    }

    /** It tears in the middle, and both halves shoot back to where they are held. */
    public void snap() {
        if (!pieces.isEmpty() && snapped < 0) snapped = 0;
    }

    /** Somebody pulls it tight, and after that many ticks it snaps. */
    public void pluck(int ticks) {
        slack = 0;
        tight = true;
        lasts = age + ticks;
    }

    boolean isGone() {
        return pieces.isEmpty();
    }

    void tick() {
        if (pieces.isEmpty()) return;
        age++;
        if (lasts > 0 && age >= lasts) snap();
        if (snapped >= 0 && ++snapped > SNAP_TICKS) {
            close();
            return;
        }
        if (age % STEP_TICKS == 0) shape();
    }

    void close() {
        pieces.forEach(BlockDisplay::remove);
        pieces.clear();
        anchor = null;
        snapped = -1;
        age = 0;
    }

    private void spawn(Location place) {
        // The pieces stay where they are and only their shape changes, so that all of them move together.
        anchor = place.clone();
        anchor.setRotation(0, 0);
        for (Material strand : strands) for (int segment = 0; segment < SEGMENTS; segment++) {
            pieces.add(anchor.getWorld().spawn(anchor, BlockDisplay.class, piece -> {
                piece.setPersistent(false);
                piece.setBlock(strand.createBlockData());
                piece.setBrightness(new Display.Brightness(15, 15));
                piece.setViewRange(2);
                piece.setInterpolationDuration(STEP_TICKS);
                // It becomes visible with its first shape.
                piece.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(), new Quaternionf()));
            }));
        }
    }

    private void shape() {
        double left = snapped < 0 ? 1 : 1 - (double) snapped / SNAP_TICKS;
        float width = (float) ((tight ? TIGHT_WIDTH : LOOSE_WIDTH) * (snapped < 0 ? 1 : Math.sqrt(left)));
        for (int strand = 0; strand < strands.length; strand++) {
            Vector3f begin = point(0, strand, left);
            for (int segment = 0; segment < SEGMENTS; segment++) {
                Vector3f end = point(segment + 1, strand, left);
                boolean torn = snapped >= 0 && segment == SEGMENTS / 2;
                stretch(pieces.get(strand * SEGMENTS + segment), begin, end, torn ? 0 : width);
                begin = end;
            }
        }
    }

    /** @param left how much of its length is left after it snapped */
    private Vector3f point(int index, int strand, double left) {
        double part = (double) index / SEGMENTS;
        boolean first = index <= SEGMENTS / 2;
        double along = first ? part * left : 1 - (1 - part) * left;
        double belly = Math.sin(part * Math.PI);
        double swing = belly * slack;
        double x = swing * Math.cos(age * 0.05) + belly * swing * 0.3 * Math.sin(age * 0.09 + part * 7);
        double z = swing * Math.sin(age * 0.05) + belly * swing * 0.3 * Math.cos(age * 0.07 + part * 6);
        if (tight) x += belly * 0.04 * Math.sin(age * 2.1 + part * 9);
        // Torn ends whip around while they shoot back.
        double whip = (1 - left) * left * 2 * Math.sin(part * Math.PI);
        double angle = index * TWIST + strand * Math.PI;
        x += Math.cos(angle) * STRAND_DISTANCE + whip * Math.sin(age * 0.9 + part * 8);
        z += Math.sin(angle) * STRAND_DISTANCE + whip * Math.cos(age * 0.8 + part * 8);
        Vector place = from.clone().add(to.clone().subtract(from).multiply(along)).subtract(anchor.toVector());
        return new Vector3f((float) (place.getX() + x), (float) place.getY(), (float) (place.getZ() + z));
    }

    private static void stretch(BlockDisplay piece, Vector3f begin, Vector3f end, float width) {
        // Always upwards, because a turn by half a circle has no clear axis and the pieces would spin.
        Vector3f low = begin.y <= end.y ? begin : end;
        Vector3f way = new Vector3f(low == begin ? end : begin).sub(low);
        float length = way.length();
        Quaternionf turn = length < 1e-4 ? new Quaternionf() : new Quaternionf().rotationTo(new Vector3f(0, 1, 0), way.div(length));
        Vector3f corner = turn.transform(new Vector3f(-width / 2, 0, -width / 2)).add(low);
        piece.setInterpolationDelay(0);
        // A little longer than needed, so that there are no gaps in the bends.
        piece.setTransformation(new Transformation(corner, turn, new Vector3f(width, length + width / 2, width), new Quaternionf()));
    }
}
