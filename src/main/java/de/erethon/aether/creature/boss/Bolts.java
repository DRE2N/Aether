package de.erethon.aether.creature.boss;

import de.erethon.spellbook.spells.vfx.BlockBurst;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/** Projectiles of a boss that fly straight on and hit whoever is in their way. Whoever steps aside is safe. */
final class Bolts {

    enum Kind {
        /** Magic of the necromancer. */
        MAGIC("crypt_bolt", 0.9f, Material.MAGENTA_STAINED_GLASS),
        /** What a dome has thrown back. */
        STEEL("crypt_shard", 0.9f, Material.LIGHT_GRAY_STAINED_GLASS);

        private final NamespacedKey model;
        private final float size;
        private final Material splinters;

        Kind(String model, float size, Material splinters) {
            this.model = new NamespacedKey("aether", model);
            this.size = size;
            this.splinters = splinters;
        }
    }

    private static final int STEP_TICKS = 2;
    /** Half the height of a player, and how far the middle of that is above their feet. */
    private static final double HALF_PLAYER = 0.9;

    private final class Bolt {
        private final Kind kind;
        private final ItemDisplay display;
        private final Vector step;
        private final double radius;
        private final Consumer<Player> hit;
        private Location place;
        private int left;

        private Bolt(Kind kind, ItemDisplay display, Location place, Vector step, double radius, int left, Consumer<Player> hit) {
            this.kind = kind;
            this.display = display;
            this.place = place;
            this.step = step;
            this.radius = radius;
            this.left = left;
            this.hit = hit;
        }

        /** @return whether it is gone */
        private boolean tick(Collection<Player> players) {
            Vector from = place.toVector();
            for (Player player : players) {
                if (player.getWorld() != place.getWorld() || !passes(from, step, player.getLocation().toVector(), radius)) continue;
                burst();
                hit.accept(player);
                return true;
            }
            if (place.getWorld().rayTraceBlocks(place, step, step.length(), FluidCollisionMode.NEVER, true) != null || --left <= 0) {
                burst();
                return true;
            }
            place = place.clone().add(step);
            // It is always sent ahead, so that it moves evenly.
            if (left % STEP_TICKS == 0) display.teleport(place.clone().add(step.clone().multiply(STEP_TICKS - 1)));
            return false;
        }

        private void burst() {
            BlockBurst.show(boss, place, kind.splinters, 24, 0.2, 0.2);
            display.remove();
        }
    }

    private final LivingEntity boss;
    private final List<Bolt> bolts = new ArrayList<>();

    Bolts(@NotNull LivingEntity boss) {
        this.boss = boss;
    }

    /**
     * Whether something that moves from one place by a step comes close to a player.
     *
     * @param feet where the player stands
     */
    static boolean passes(@NotNull Vector from, @NotNull Vector step, @NotNull Vector feet, double radius) {
        Vector middle = feet.clone().add(new Vector(0, HALF_PLAYER, 0)).subtract(from);
        double along = Math.clamp(middle.dot(step) / Math.max(1e-6, step.lengthSquared()), 0, 1);
        Vector off = middle.subtract(step.clone().multiply(along));
        return Math.abs(off.getY()) <= HALF_PLAYER + radius / 2 && Math.hypot(off.getX(), off.getZ()) <= radius;
    }

    /**
     * @param way    where it flies, of any length
     * @param speed  blocks per tick
     * @param radius how close it has to come to a player, in blocks
     * @param ticks  after that it is gone
     * @param hit    gets the first player in its way
     */
    void fly(@NotNull Kind kind, @NotNull Location from, @NotNull Vector way, double speed, double radius, int ticks, @NotNull Consumer<Player> hit) {
        Vector step = way.clone().normalize().multiply(speed);
        Location place = from.clone();
        place.setDirection(step);
        bolts.add(new Bolt(kind, show(place, kind), place, step, radius, ticks, hit));
    }

    private static ItemDisplay show(Location place, Kind kind) {
        return place.getWorld().spawn(place, ItemDisplay.class, display -> {
            ItemStack item = new ItemStack(Material.PAPER);
            item.editMeta(meta -> meta.setItemModel(kind.model));
            display.setPersistent(false);
            display.setItemStack(item);
            display.setViewRange(2);
            display.setTeleportDuration(STEP_TICKS);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(kind.size, kind.size, kind.size), new Quaternionf()));
        });
    }

    /** To be called every tick with everybody who takes part. */
    void tick(@NotNull Collection<Player> players) {
        // Whatever hits can shoot more of them, or end them all.
        for (Bolt bolt : List.copyOf(bolts)) if (bolts.contains(bolt) && bolt.tick(players)) bolts.remove(bolt);
    }

    boolean isEmpty() {
        return bolts.isEmpty();
    }

    void clear() {
        bolts.forEach(bolt -> bolt.display.remove());
        bolts.clear();
    }
}
