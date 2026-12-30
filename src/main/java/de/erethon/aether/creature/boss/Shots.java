package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Small things that fly through a fight. They only show what the boss does and hit nobody. */
final class Shots {

    enum Kind {
        SPIKE("brood_spike", 1.5f), SILK("brood_web", 1.6f), VENOM("brood_venom", 0.9f), FEATHER("strix_feather", 1.5f);

        private final NamespacedKey model;
        private final float size;

        Kind(String model, float size) {
            this.model = new NamespacedKey("aether", model);
            this.size = size;
        }
    }

    private static final class Shot {
        private final ItemDisplay display;
        private final Location from;
        private final Location to;
        private final int ticks;
        private final double arch;
        private int age;

        private Shot(ItemDisplay display, Location from, Location to, int ticks, double arch) {
            this.display = display;
            this.from = from;
            this.to = to;
            this.ticks = ticks;
            this.arch = arch;
        }

        /** @return whether it has arrived */
        private boolean tick() {
            age++;
            // Those that fly straight only need to know where to go. It has to be there for a tick before it can move.
            if (arch == 0 && age == 1) display.teleport(to);
            if (arch > 0) {
                double t = Math.min(1, (double) age / ticks);
                Location place = from.clone().add(to.clone().subtract(from).multiply(t)).add(0, 4 * arch * t * (1 - t), 0);
                place.setYaw(from.getYaw() + 20 * age);
                display.teleport(place);
            }
            return age > ticks + 1;
        }
    }

    private final List<Shot> shots = new ArrayList<>();

    static ItemDisplay show(@NotNull Location place, @NotNull Kind kind, float size) {
        return place.getWorld().spawn(place, ItemDisplay.class, display -> {
            ItemStack item = new ItemStack(Material.PAPER);
            item.editMeta(meta -> meta.setItemModel(kind.model));
            display.setPersistent(false);
            display.setItemStack(item);
            display.setViewRange(2);
            display.setBrightness(new Display.Brightness(12, 12));
            display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size, size, size), new Quaternionf()));
        });
    }

    /** @param arch how high it flies above a straight line, in blocks */
    void fly(@NotNull Kind kind, @NotNull Location from, @NotNull Location to, int ticks, double arch) {
        Location start = from.clone(), end = to.clone();
        start.setDirection(end.toVector().subtract(start.toVector()));
        end.setDirection(start.getDirection());
        ItemDisplay display = show(start, kind, kind.size);
        display.setTeleportDuration(arch == 0 ? ticks : 2);
        shots.add(new Shot(display, start, end, ticks, arch));
    }

    void tick() {
        shots.removeIf(shot -> {
            if (!shot.tick()) return false;
            shot.display.remove();
            return true;
        });
    }

    void clear() {
        shots.forEach(shot -> shot.display.remove());
        shots.clear();
    }
}
