package de.erethon.aether.creature.boss;

import de.erethon.spellbook.spells.vfx.BlockBurst;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Pillars around the middle of a fight, which cast a shadow away from it. They grow out of the ground and only take the
 * place of air, so that nothing is lost when they break. If a server stopped while they stood, they are taken over.
 */
final class Pillars {

    private static final int COUNT = 4;
    private static final int HEIGHT = 9;
    private static final double SHAFT = 1.6;
    /** Foot and head are wider. */
    private static final double WIDE = 2.3;
    private static final int GROW_TICKS = 4;
    private static final double PUSH = 0.5;
    /** Half of the width that hides somebody at the pillar itself. The shadow gets wider behind it. */
    static final double HALF_SHADOW = 1.6;

    /** @param x blocks from the middle, and so is z */
    private static final class Pillar {
        private final int x;
        private final int z;
        private int grown;
        private boolean broken;

        private Pillar(int x, int z) {
            this.x = x;
            this.z = z;
        }

        private boolean stands() {
            return !broken && grown > 0;
        }
    }

    private final LivingEntity boss;
    private final Location middle;
    private final List<Pillar> pillars = new ArrayList<>();
    private int age;

    Pillars(@NotNull LivingEntity boss, @NotNull Location middle, double radius) {
        this.boss = boss;
        this.middle = middle.clone();
        for (int i = 0; i < COUNT; i++) {
            double angle = Math.PI / 4 + i * 2 * Math.PI / COUNT;
            pillars.add(new Pillar((int) Math.round(Math.cos(angle) * radius), (int) Math.round(Math.sin(angle) * radius)));
        }
    }

    /** To be called every tick. They only grow where nobody stands. */
    void tick(@NotNull Collection<Player> players) {
        if (++age % GROW_TICKS != 0) return;
        for (Pillar pillar : pillars) {
            if (pillar.broken || pillar.grown == HEIGHT || isPushing(pillar, players)) continue;
            layer(pillar, pillar.grown++);
            if (pillar.grown == 1 || pillar.grown == HEIGHT) play(pillar, Sound.BLOCK_DEEPSLATE_BRICKS_PLACE, 0.5f);
        }
    }

    private boolean isPushing(Pillar pillar, Collection<Player> players) {
        boolean blocked = false;
        for (Player player : players) {
            double x = player.getLocation().getX() - middle.getX() - pillar.x, z = player.getLocation().getZ() - middle.getZ() - pillar.z;
            double away = Math.hypot(x, z);
            if (away > WIDE + 0.8 || Math.abs(player.getLocation().getY() - middle.getY()) > HEIGHT + 1) continue;
            blocked = true;
            player.setVelocity((away < 0.1 ? new Vector(-pillar.x, 0, -pillar.z).normalize() : new Vector(x / away, 0, z / away)).multiply(PUSH).setY(0.2));
        }
        return blocked;
    }

    private void layer(Pillar pillar, int y) {
        for (Block block : blocks(pillar, y)) if (block.isEmpty()) block.setType(material(y), false);
    }

    private static Material material(int y) {
        return y == 0 ? Material.CHISELED_QUARTZ_BLOCK : y == HEIGHT - 1 ? Material.GOLD_BLOCK : Material.QUARTZ_PILLAR;
    }

    private List<Block> blocks(Pillar pillar, int y) {
        double radius = y == 0 || y == HEIGHT - 1 ? WIDE : SHAFT;
        List<Block> result = new ArrayList<>();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.hypot(dx, dz) <= radius) result.add(place(pillar).add(dx, y, dz).getBlock());
            }
        }
        return result;
    }

    private Location place(Pillar pillar) {
        return middle.clone().add(pillar.x, 0, pillar.z);
    }

    /** @return where they stand, for marking their shadows */
    List<Location> standing() {
        return pillars.stream().filter(Pillar::stands).map(this::place).toList();
    }

    /** Hides whoever stands behind a pillar, and breaks every pillar that hid somebody. */
    List<Player> hide(@NotNull Collection<Player> players) {
        List<Player> hidden = new ArrayList<>();
        List<Pillar> used = new ArrayList<>();
        for (Player player : players) {
            Pillar pillar = coverOf(player);
            if (pillar == null) continue;
            hidden.add(player);
            if (!used.contains(pillar)) used.add(pillar);
        }
        used.forEach(this::shatter);
        return hidden;
    }

    /** @return whether that player would be hidden if the light came now */
    boolean covers(@NotNull Player player) {
        return coverOf(player) != null;
    }

    private @Nullable Pillar coverOf(Player player) {
        double x = player.getLocation().getX() - middle.getX(), z = player.getLocation().getZ() - middle.getZ();
        return pillars.stream().filter(pillar -> pillar.stands() && hides(pillar.x, pillar.z, x, z)).findFirst().orElse(null);
    }

    /** @return whether a pillar keeps light from the middle away from a place, both seen from the middle */
    static boolean hides(double pillarX, double pillarZ, double x, double z) {
        double far = Math.hypot(pillarX, pillarZ);
        double along = (x * pillarX + z * pillarZ) / far;
        double aside = Math.abs(x * pillarZ - z * pillarX) / far;
        return along > far && aside <= HALF_SHADOW * along / far;
    }

    void breakAll() {
        pillars.forEach(this::shatter);
    }

    private void shatter(Pillar pillar) {
        if (pillar.stands()) {
            BlockBurst.show(boss, place(pillar).add(0, HEIGHT / 2.0, 0), Material.QUARTZ_BLOCK, 220, 0.9, HEIGHT / 4.0);
            BlockBurst.show(boss, place(pillar).add(0, HEIGHT - 1, 0), Material.GOLD_BLOCK, 60, 1, 0.5);
            play(pillar, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 0.7f);
            play(pillar, Sound.BLOCK_DEEPSLATE_BRICKS_BREAK, 0.5f);
        }
        remove(pillar);
        pillar.broken = true;
    }

    /** They are gone without a sound. */
    void clear() {
        pillars.forEach(this::remove);
    }

    private void remove(Pillar pillar) {
        for (int y = 0; y < pillar.grown; y++) {
            for (Block block : blocks(pillar, y)) if (block.getType() == material(y)) block.setType(Material.AIR, false);
        }
        pillar.grown = 0;
    }

    /** All of them grow once more. */
    void restore() {
        clear();
        pillars.forEach(pillar -> pillar.broken = false);
    }

    private void play(Pillar pillar, Sound sound, float pitch) {
        Location place = place(pillar);
        place.getWorld().playSound(place, sound, SoundCategory.HOSTILE, 2, pitch);
    }
}
