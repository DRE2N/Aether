package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Light that runs from one place to another for a moment: her stare, and the bolt that hits her when a riddle is solved. */
final class StrixRays {

    private static final int BOLT_TICKS = 5;
    private static final int BOLT_TIMES = 3;
    private static final int BOLT_PARTS = 9;
    private static final double BOLT_SWING = 0.9;
    private static final float BOLT_WIDTH = 0.22f;
    private static final float STARE_WIDTH = 0.14f;

    private static final class Ray {
        private final List<BlockDisplay> parts;
        private int left;

        private Ray(List<BlockDisplay> parts, int left) {
            this.parts = parts;
            this.left = left;
        }
    }

    private record Bolt(Location from, Location to, int[] left) {
    }

    private final List<Ray> rays = new ArrayList<>();
    private final List<Bolt> bolts = new ArrayList<>();

    /** A bolt that jumps to another way a few times. */
    void bolt(@NotNull Location from, @NotNull Location to) {
        bolts.add(new Bolt(from.clone(), to.clone(), new int[]{BOLT_TIMES * BOLT_TICKS}));
    }

    /** A straight ray in the colour of her eyes. */
    void stare(@NotNull Location from, @NotNull Location to, int ticks) {
        rays.add(new Ray(List.of(part(from, to, Material.SHROOMLIGHT, STARE_WIDTH)), ticks));
    }

    void tick() {
        bolts.removeIf(bolt -> {
            if (bolt.left[0] % BOLT_TICKS == 0) rays.add(new Ray(jagged(bolt.from, bolt.to), BOLT_TICKS));
            return --bolt.left[0] <= 0;
        });
        rays.removeIf(ray -> {
            if (--ray.left > 0) return false;
            ray.parts.forEach(BlockDisplay::remove);
            return true;
        });
    }

    private static List<BlockDisplay> jagged(Location from, Location to) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<BlockDisplay> parts = new ArrayList<>();
        Location last = from;
        for (int i = 1; i <= BOLT_PARTS; i++) {
            Location next = from.clone().add(to.clone().subtract(from).multiply((double) i / BOLT_PARTS));
            if (i < BOLT_PARTS) next.add(random.nextDouble(-BOLT_SWING, BOLT_SWING), random.nextDouble(-BOLT_SWING, BOLT_SWING), random.nextDouble(-BOLT_SWING, BOLT_SWING));
            parts.add(part(last, next, Material.SEA_LANTERN, BOLT_WIDTH));
            last = next;
        }
        return parts;
    }

    private static BlockDisplay part(Location from, Location to, Material material, float width) {
        Vector way = to.toVector().subtract(from.toVector());
        Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), way.lengthSquared() < 1e-6 ? new Vector3f(0, 0, 1) : way.toVector3f().normalize());
        Vector3f aside = turn.transform(new Vector3f(-width / 2, -width / 2, 0));
        Location place = from.clone();
        place.setRotation(0, 0);
        return place.getWorld().spawn(place, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(material.createBlockData());
            display.setBrightness(new Display.Brightness(15, 15));
            display.setViewRange(2);
            display.setTransformation(new Transformation(aside, turn, new Vector3f(width, width, (float) way.length()), new Quaternionf()));
        });
    }

    void clear() {
        bolts.clear();
        rays.forEach(ray -> ray.parts.forEach(BlockDisplay::remove));
        rays.clear();
    }
}
