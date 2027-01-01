package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.aether.combat.LeshySettings;
import de.erethon.hecate.events.PlayerDodgeEvent;
import de.erethon.spellbook.Spellbook;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Roots that hold players where they are, until they let go or a roll tears them off. They can still fight and dodge.
 * Whoever was held is safe from the next ones for a while.
 */
final class Snares implements Listener {

    private static final NamespacedKey KEY = new NamespacedKey("aether", "snare");
    /** Takes away all of it, whatever else makes them faster. */
    private static final AttributeModifier HOLD = new AttributeModifier(KEY, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY);
    private static final List<Attribute> HELD = List.of(Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH);
    private static final int SAFE_TICKS = 80;
    private static final float WIDTH = 0.95f;
    private static final float HEIGHT = 0.7f;

    private static final class Snare {
        private final BlockDisplay roots;
        private int left;

        private Snare(BlockDisplay roots, int left) {
            this.roots = roots;
            this.left = left;
        }
    }

    private final int ticks;
    private final Map<UUID, Snare> snares = new HashMap<>();
    /** Ticks in which nothing can hold them. */
    private final Map<UUID, Integer> safe = new HashMap<>();

    Snares(@NotNull ActionBoss boss, @NotNull LeshySettings settings) {
        ticks = (int) Math.round(settings.snareSeconds() * 20);
        Bukkit.getPluginManager().registerEvents(this, Aether.getInstance());
    }

    /** Does nothing to players who are already held, have just been held, or cannot be controlled. */
    void hold(@NotNull Player player) {
        UUID id = player.getUniqueId();
        if (snares.containsKey(id) || safe.containsKey(id) || Spellbook.getInstance().isCCImmune(player)) return;
        for (Attribute attribute : HELD) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null) continue;
            instance.removeModifier(KEY);
            instance.addTransientModifier(HOLD);
        }
        player.setVelocity(new Vector(0, Math.min(0, player.getVelocity().getY()), 0));
        snares.put(id, new Snare(grow(player), ticks));
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_ROOTS_PLACE, SoundCategory.HOSTILE, 1.6f, 0.6f);
    }

    private static BlockDisplay grow(Player player) {
        return player.getWorld().spawn(upright(player), BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(Material.MANGROVE_ROOTS.createBlockData());
            display.setTeleportDuration(1);
            // Blocks are drawn from their corner.
            display.setTransformation(new Transformation(new Vector3f(-WIDTH / 2, 0, -WIDTH / 2), new Quaternionf(), new Vector3f(WIDTH, HEIGHT, WIDTH), new Quaternionf()));
        });
    }

    private static Location upright(Player player) {
        Location feet = player.getLocation();
        feet.setRotation(0, 0);
        return feet;
    }

    boolean holds(@NotNull Player player) {
        return snares.containsKey(player.getUniqueId());
    }

    boolean anyHeld() {
        return !snares.isEmpty();
    }

    /** To be called every tick with everybody who takes part. */
    void tick(@NotNull Collection<Player> players) {
        safe.replaceAll((id, left) -> left - 1);
        safe.values().removeIf(left -> left <= 0);
        for (UUID id : List.copyOf(snares.keySet())) {
            Player player = Bukkit.getPlayer(id);
            Snare snare = snares.get(id);
            if (player == null || !players.contains(player) || --snare.left <= 0) release(id);
            else snare.roots.teleport(upright(player));
        }
    }

    @EventHandler
    public void onDodge(PlayerDodgeEvent event) {
        Player player = event.getPlayer();
        if (!holds(player)) return;
        release(player.getUniqueId());
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_MANGROVE_ROOTS_BREAK, SoundCategory.HOSTILE, 1.5f, 0.8f);
        player.getWorld().spawnParticle(Particle.BLOCK, player.getLocation().add(0, 0.4, 0), 24, 0.3, 0.3, 0.3, Material.MANGROVE_ROOTS.createBlockData());
    }

    /** Lets go of somebody who is not there any more. */
    void free(@NotNull Player player) {
        release(player.getUniqueId());
    }

    private void release(UUID id) {
        Snare snare = snares.remove(id);
        if (snare == null) return;
        snare.roots.remove();
        safe.put(id, SAFE_TICKS);
        Player player = Bukkit.getPlayer(id);
        if (player == null) return;
        for (Attribute attribute : HELD) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null) instance.removeModifier(KEY);
        }
    }

    void clear() {
        List.copyOf(snares.keySet()).forEach(this::release);
        safe.clear();
    }

    void close() {
        clear();
        HandlerList.unregisterAll(this);
    }
}
