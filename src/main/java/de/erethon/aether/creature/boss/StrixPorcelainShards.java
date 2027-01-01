package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.spellbook.spells.vfx.BlockBurst;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

/** Pieces of porcelain that fly. They only show what happens and hit nobody, and go on after the figure is gone. */
final class StrixPorcelainShards {

    private static final Material GLAZE = Material.SMOOTH_QUARTZ;
    private static final Material PAINT = Material.BLUE_TERRACOTTA;
    /** Every how many pieces there is a painted one. */
    private static final int PAINTED = 4;
    private static final int BURST_PIECES = 16;
    private static final int BURST_TICKS = 9;
    private static final double BURST_REACH = 3.2;
    private static final int LIES_FOR = 8;

    /** From the middle of the body to all sides and down to the ground, where they lie for a moment. */
    static void burst(@NotNull LivingEntity source, @NotNull Location from, double ground, double size) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < BURST_PIECES; i++) {
            Vector way = new Vector(1, 0, 0).rotateAroundY(2 * Math.PI * (i + random.nextDouble()) / BURST_PIECES);
            Location to = from.clone().add(way.multiply(BURST_REACH * size * random.nextDouble(0.4, 1)));
            to.setY(ground + 0.08);
            throwPiece(from.clone().add(0, random.nextDouble(-1, 1) * size, 0), to, BURST_TICKS, LIES_FOR, 0.8 * size, i);
        }
        dust(source, from, 70, 0.8 * size);
    }

    /** One after the other along a line. */
    static void volley(@NotNull Location from, @NotNull Location to, int pieces, int ticks) {
        for (int i = 0; i < pieces; i++) {
            Location end = to.clone().subtract(to.clone().subtract(from).toVector().multiply(0.18 * i));
            throwPiece(from, end, ticks, 2, 0.8, i + 1);
        }
    }

    static void dust(@NotNull LivingEntity source, @NotNull Location place, int count, double wide) {
        BlockBurst.show(source, place, GLAZE, count, wide, wide);
    }

    private static void throwPiece(Location from, Location to, int ticks, int lies, double size, int number) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vector3f scale = new Vector3f((float) (random.nextDouble(0.25, 0.5) * size), (float) (0.08 * size), (float) (random.nextDouble(0.3, 0.7) * size));
        Location start = from.clone(), end = to.clone();
        start.setDirection(end.toVector().subtract(start.toVector()));
        end.setRotation(start.getYaw(), 0);
        BlockDisplay piece = start.getWorld().spawn(start, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock((number % PAINTED == 0 ? PAINT : GLAZE).createBlockData());
            display.setBrightness(new Display.Brightness(12, 12));
            display.setTeleportDuration(ticks);
            display.setInterpolationDuration(ticks);
            display.setTransformation(turned(scale, new Quaternionf().rotateXYZ(random.nextFloat(6), random.nextFloat(6), random.nextFloat(6))));
        });
        // A client has to know it for a tick before it can move it.
        later(1, () -> {
            piece.teleport(end);
            piece.setInterpolationDelay(0);
            piece.setTransformation(turned(scale, new Quaternionf().rotateY(random.nextFloat(6))));
        });
        later(1 + ticks + lies, piece::remove);
    }

    private static void later(int ticks, Runnable what) {
        Bukkit.getScheduler().runTaskLater(Aether.getInstance(), what, ticks);
    }

    /** Around its middle, although blocks begin at a corner. */
    private static Transformation turned(Vector3f scale, Quaternionf rotation) {
        Vector3f corner = rotation.transform(new Vector3f(scale).mul(-0.5f));
        return new Transformation(corner, rotation, scale, new Quaternionf());
    }

    private StrixPorcelainShards() {
    }
}
