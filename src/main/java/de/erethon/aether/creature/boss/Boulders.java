package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Rocks that fall from the ceiling to fixed places and then give cover. They only take the place of air, so that nothing is
 * lost when they break. If a server stopped while they stood, they are taken over.
 */
final class Boulders {

    /** Half of the width that hides somebody at the rock itself. The shadow gets wider behind it. */
    static final double HALF_SHADOW = 2.1;
    /** Around it, for whoever is below it when it lands. */
    static final double IMPACT = 2.8;
    private static final double[] LAYERS = {2.4, 2.4, 1.9, 1.3};
    private static final Material[] STONES = {Material.TUFF, Material.COBBLED_DEEPSLATE, Material.TUFF, Material.DEEPSLATE, Material.ANDESITE};
    private static final int FALL_TICKS = 12;
    private static final double HEIGHT = 17;

    private static final class Boulder {
        private final Location place;
        private final List<BlockDisplay> falling = new ArrayList<>();
        /** Ticks until it lands, or -1. */
        private int landsIn = -1;
        private boolean stands;
        private boolean used;

        private Boulder(Location place) {
            this.place = place;
        }
    }

    private final List<Boulder> boulders = new ArrayList<>();

    Boulders(@NotNull Location middle) {
        for (int angle : BroodMoves.ROCKS) {
            // The middle of a block, or the rock would not be round.
            Location place = BroodMoves.at(middle, angle, BroodMoves.ROCK_RADIUS);
            boulders.add(new Boulder(new Location(place.getWorld(), Math.floor(place.getX()) + 0.5, middle.getY(), Math.floor(place.getZ()) + 0.5)));
        }
        clear();
    }

    List<Location> places() {
        return boulders.stream().map(boulder -> boulder.place.clone()).toList();
    }

    /** @param ticks until it lands */
    void drop(int number, int ticks) {
        Boulder boulder = boulders.get(number);
        remove(boulder);
        boulder.used = false;
        boulder.landsIn = ticks;
    }

    /** To be called every tick. */
    void tick(@NotNull Collection<Player> players) {
        for (Boulder boulder : boulders) {
            if (boulder.landsIn < 0) continue;
            if (boulder.landsIn == FALL_TICKS + 1) appear(boulder);
            // They have to be there for a tick before they can move.
            if (boulder.landsIn == FALL_TICKS - 1) boulder.falling.forEach(piece -> piece.teleport(boulder.place));
            if (boulder.landsIn-- == 0) land(boulder, players);
        }
    }

    private void appear(Boulder boulder) {
        Location above = boulder.place.clone().add(0, HEIGHT, 0);
        above.setRotation(0, 0);
        float[][] parts = {{0, 0, 0, 3.6f, 0.5f}, {1.1f, 0.4f, 0.6f, 2.4f, 1.3f}, {-0.9f, 1.2f, -0.5f, 2.6f, 2.2f}};
        for (int i = 0; i < parts.length; i++) {
            float[] part = parts[i];
            Material stone = STONES[i];
            boulder.falling.add(above.getWorld().spawn(above, BlockDisplay.class, piece -> {
                piece.setPersistent(false);
                piece.setBlock(stone.createBlockData());
                piece.setViewRange(2);
                piece.setTeleportDuration(FALL_TICKS - 1);
                piece.setBrightness(new Display.Brightness(9, 9));
                Quaternionf turn = new Quaternionf().rotateXYZ(part[4] * 0.3f, part[4], part[4] * 0.2f);
                Vector3f corner = turn.transform(new Vector3f(-part[3] / 2, -part[3] / 2, -part[3] / 2)).add(part[0], part[1] + 1.7f, part[2]);
                piece.setTransformation(new Transformation(corner, turn, new Vector3f(part[3], part[3], part[3]), new Quaternionf()));
            }));
        }
        above.getWorld().playSound(above, Sound.BLOCK_POINTED_DRIPSTONE_BREAK, SoundCategory.HOSTILE, 2.5f, 0.5f);
        above.getWorld().spawnParticle(Particle.BLOCK, above, 40, 1.2, 0.3, 1.2, Material.TUFF.createBlockData());
    }

    private void land(Boulder boulder, Collection<Player> players) {
        boulder.falling.forEach(BlockDisplay::remove);
        boulder.falling.clear();
        for (int y = 0; y < LAYERS.length; y++) for (Block block : blocks(boulder, y)) if (block.isEmpty()) block.setType(material(block), false);
        boulder.stands = true;
        for (Player player : players) moveOut(boulder, player);
        burst(boulder, 90);
        play(boulder, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 0.7f);
    }

    /** Nobody may be stuck in it. */
    private void moveOut(Boulder boulder, Player player) {
        Vector away = player.getLocation().toVector().subtract(boulder.place.toVector());
        if (away.getY() < -1 || away.getY() > LAYERS.length || Math.hypot(away.getX(), away.getZ()) > LAYERS[0] + 0.8) return;
        Vector flat = away.setY(0);
        flat = flat.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : flat.normalize();
        Location edge = boulder.place.clone().add(flat.multiply(LAYERS[0] + 1.1));
        if (!edge.getBlock().isPassable() || !edge.clone().add(0, 1, 0).getBlock().isPassable()) return;
        edge.setDirection(player.getLocation().getDirection());
        player.teleport(edge);
    }

    private static Material material(Block block) {
        return STONES[Math.floorMod(block.getX() * 31 + block.getY() * 17 + block.getZ() * 13, STONES.length)];
    }

    private static List<Block> blocks(Boulder boulder, int y) {
        List<Block> result = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) if (Math.hypot(dx, dz) <= LAYERS[y]) result.add(boulder.place.clone().add(dx, y, dz).getBlock());
        }
        return result;
    }

    /** @return where they stand, for marking their shadows */
    List<Location> standing() {
        return boulders.stream().filter(boulder -> boulder.stands).map(boulder -> boulder.place.clone()).toList();
    }

    /** @return whether a rock keeps something that flies from the middle away from that player. It remembers that it was used. */
    boolean covers(@NotNull Location middle, @NotNull Player player) {
        Boulder boulder = coverOf(middle, player);
        if (boulder != null) boulder.used = true;
        return boulder != null;
    }

    boolean isBehind(@NotNull Location middle, @NotNull Player player) {
        return coverOf(middle, player) != null;
    }

    private @Nullable Boulder coverOf(Location middle, Player player) {
        Vector place = player.getLocation().toVector().subtract(middle.toVector());
        return boulders.stream().filter(boulder -> boulder.stands && BroodMoves.hides(boulder.place.toVector().subtract(middle.toVector()), place)).findFirst().orElse(null);
    }

    /** @return how far something flies from the middle until it hits a rock, or that distance if there is none */
    double free(@NotNull Location middle, @NotNull Vector way, double most) {
        double free = most;
        for (Boulder boulder : boulders) {
            if (!boulder.stands) continue;
            Vector rock = boulder.place.toVector().subtract(middle.toVector());
            double along = rock.getX() * way.getX() + rock.getZ() * way.getZ(), aside = Math.abs(rock.getX() * way.getZ() - rock.getZ() * way.getX());
            if (along > 0 && aside < LAYERS[0]) free = Math.min(free, along - 1.5);
        }
        return free;
    }

    /** Those that hid somebody break. */
    void breakUsed() {
        for (Boulder boulder : boulders) if (boulder.used) shatter(boulder);
    }

    void breakAll() {
        boulders.forEach(this::shatter);
    }

    private void shatter(Boulder boulder) {
        if (boulder.stands) {
            burst(boulder, 200);
            play(boulder, Sound.BLOCK_DEEPSLATE_BRICKS_BREAK, 0.5f);
            play(boulder, Sound.ITEM_MACE_SMASH_GROUND, 0.7f);
        }
        remove(boulder);
    }

    private static void burst(Boulder boulder, int count) {
        boulder.place.getWorld().spawnParticle(Particle.BLOCK, boulder.place.clone().add(0, 1.6, 0), count, 1.2, 1, 1.2, Material.TUFF.createBlockData());
        boulder.place.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, boulder.place.clone().add(0, 0.5, 0), count / 10, 1.6, 0.3, 1.6, 0.02);
    }

    /** They are gone without a sound. */
    void clear() {
        boulders.forEach(Boulders::remove);
    }

    private static void remove(Boulder boulder) {
        boulder.falling.forEach(BlockDisplay::remove);
        boulder.falling.clear();
        for (int y = 0; y < LAYERS.length; y++) for (Block block : blocks(boulder, y)) if (block.getType() == material(block)) block.setType(Material.AIR, false);
        boulder.stands = false;
        boulder.used = false;
        boulder.landsIn = -1;
    }

    private static void play(Boulder boulder, Sound sound, float pitch) {
        boulder.place.getWorld().playSound(boulder.place, sound, SoundCategory.HOSTILE, 2, pitch);
    }
}
