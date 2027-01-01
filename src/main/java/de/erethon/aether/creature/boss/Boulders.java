package de.erethon.aether.creature.boss;

import de.erethon.spellbook.spells.vfx.BlockBurst;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Rocks of different sizes that fall from the ceiling and then give cover. They only take the place of air and of small
 * things on the ground, which come back when they break.
 */
final class Boulders {

    enum Size {
        SMALL(1.5, 1.5, 1.1), MEDIUM(2.4, 2.4, 1.9, 1.3), LARGE(3.2, 3.2, 2.9, 2.3, 1.5);

        private final double[] layers;

        /** @param layers the radius of each layer, from the ground up */
        Size(double... layers) {
            this.layers = layers;
        }

        /** Also half of the width that hides somebody at the rock itself. */
        double radius() {
            return layers[0];
        }

        /** Around it, for whoever is below it when it lands. */
        double impact() {
            return layers[0] + 0.5;
        }

        int height() {
            return layers.length;
        }
    }

    private static final Material[] STONES = {Material.TUFF, Material.COBBLED_DEEPSLATE, Material.TUFF, Material.DEEPSLATE, Material.ANDESITE};
    private static final int FALL_TICKS = 12;
    private static final double HEIGHT = 17;

    private static final class Boulder {
        private final Size size;
        private final Location place;
        private final List<BlockDisplay> falling = new ArrayList<>();
        /** What was there before it, for each of its blocks. */
        private final Map<Block, BlockData> covered = new LinkedHashMap<>();
        /** Ticks until it lands, or -1. */
        private int landsIn;
        private boolean stands;
        private boolean used;

        private Boulder(Size size, Location place, int landsIn) {
            this.size = size;
            this.place = place;
            this.landsIn = landsIn;
        }
    }

    private final LivingEntity boss;
    private final List<Boulder> boulders = new ArrayList<>();

    Boulders(@NotNull LivingEntity boss) {
        this.boss = boss;
    }

    /** @param ticks until it lands */
    void drop(@NotNull BroodMoves.Rock rock, int ticks) {
        boulders.add(new Boulder(rock.size(), rock.place().clone(), ticks));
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
            // The pieces are made for a rock of the middle size.
            float scale = (float) (boulder.size.radius() / Size.MEDIUM.radius()), wide = part[3] * scale;
            boulder.falling.add(above.getWorld().spawn(above, BlockDisplay.class, piece -> {
                piece.setPersistent(false);
                piece.setBlock(stone.createBlockData());
                piece.setViewRange(2);
                piece.setTeleportDuration(FALL_TICKS - 1);
                piece.setBrightness(new Display.Brightness(9, 9));
                Quaternionf turn = new Quaternionf().rotateXYZ(part[4] * 0.3f, part[4], part[4] * 0.2f);
                Vector3f corner = turn.transform(new Vector3f(-wide / 2, -wide / 2, -wide / 2)).add(part[0] * scale, (part[1] + 1.7f) * scale, part[2] * scale);
                piece.setTransformation(new Transformation(corner, turn, new Vector3f(wide, wide, wide), new Quaternionf()));
            }));
        }
        above.getWorld().playSound(above, Sound.BLOCK_POINTED_DRIPSTONE_BREAK, SoundCategory.HOSTILE, 2.5f, 0.5f);
        BlockBurst.show(boss, above, Material.TUFF, 40, 1.2, 0.3);
    }

    private void land(Boulder boulder, Collection<Player> players) {
        boulder.falling.forEach(BlockDisplay::remove);
        boulder.falling.clear();
        for (Block block : blocks(boulder)) {
            if (!block.isEmpty() && !block.isPassable() && block.getType() != Material.MOSS_CARPET) continue;
            boulder.covered.put(block, block.getBlockData());
            block.setType(material(block), false);
        }
        boulder.stands = true;
        for (Player player : players) moveOut(boulder, player);
        burst(boulder, 90);
        play(boulder, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 0.7f);
    }

    /** Nobody may be stuck in it. */
    private void moveOut(Boulder boulder, Player player) {
        Vector away = player.getLocation().toVector().subtract(boulder.place.toVector());
        if (away.getY() < -1 || away.getY() > boulder.size.height() || Math.hypot(away.getX(), away.getZ()) > boulder.size.radius() + 0.8) return;
        Vector flat = away.setY(0);
        flat = flat.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : flat.normalize();
        Location edge = boulder.place.clone().add(flat.multiply(boulder.size.radius() + 1.1));
        if (!edge.getBlock().isPassable() || !edge.clone().add(0, 1, 0).getBlock().isPassable()) return;
        edge.setDirection(player.getLocation().getDirection());
        player.teleport(edge);
    }

    private static Material material(Block block) {
        return STONES[Math.floorMod(block.getX() * 31 + block.getY() * 17 + block.getZ() * 13, STONES.length)];
    }

    private static List<Block> blocks(Boulder boulder) {
        List<Block> result = new ArrayList<>();
        int wide = (int) boulder.size.radius();
        for (int y = 0; y < boulder.size.height(); y++) {
            for (int dx = -wide; dx <= wide; dx++) {
                for (int dz = -wide; dz <= wide; dz++) if (Math.hypot(dx, dz) <= boulder.size.layers[y]) result.add(boulder.place.clone().add(dx, y, dz).getBlock());
            }
        }
        return result;
    }

    /** @return where they stand */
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
        return boulders.stream().filter(boulder -> boulder.stands && BroodMoves.hides(boulder.place.toVector().subtract(middle.toVector()), boulder.size.radius(), place)).findFirst().orElse(null);
    }

    /** @return how far something flies from the middle until it hits a rock, or that distance if there is none */
    double free(@NotNull Location middle, @NotNull Vector way, double most) {
        double free = most;
        for (Boulder boulder : boulders) {
            if (!boulder.stands) continue;
            Vector rock = boulder.place.toVector().subtract(middle.toVector());
            double along = rock.getX() * way.getX() + rock.getZ() * way.getZ(), aside = Math.abs(rock.getX() * way.getZ() - rock.getZ() * way.getX());
            if (along > 0 && aside < boulder.size.radius()) free = Math.min(free, along - 0.6 * boulder.size.radius());
        }
        return free;
    }

    /** Those that hid somebody break. */
    void breakUsed() {
        for (Boulder boulder : List.copyOf(boulders)) if (boulder.used) shatter(boulder);
    }

    void breakAll() {
        List.copyOf(boulders).forEach(this::shatter);
    }

    private void shatter(Boulder boulder) {
        if (boulder.stands) {
            burst(boulder, 200);
            play(boulder, Sound.BLOCK_DEEPSLATE_BRICKS_BREAK, 0.5f);
            play(boulder, Sound.ITEM_MACE_SMASH_GROUND, 0.7f);
        }
        remove(boulder);
        boulders.remove(boulder);
    }

    private void burst(Boulder boulder, int count) {
        double wide = boulder.size.radius() / 2;
        BlockBurst.show(boss, boulder.place.clone().add(0, boulder.size.height() * 0.4, 0), Material.TUFF, (int) (count * wide), wide, 1);
        PlainParticles.show(boss, boulder.place, viewer -> viewer.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, boulder.place.clone().add(0, 0.5, 0), count / 10, 1.6, 0.3, 1.6, 0.02));
    }

    /** They are gone without a sound. */
    void clear() {
        boulders.forEach(Boulders::remove);
        boulders.clear();
    }

    private static void remove(Boulder boulder) {
        boulder.falling.forEach(BlockDisplay::remove);
        boulder.falling.clear();
        boulder.covered.forEach((block, before) -> {
            if (block.getType() == material(block)) block.setBlockData(before, false);
        });
        boulder.covered.clear();
        boulder.stands = false;
    }

    private static void play(Boulder boulder, Sound sound, float pitch) {
        boulder.place.getWorld().playSound(boulder.place, sound, SoundCategory.HOSTILE, 2, pitch);
    }
}
