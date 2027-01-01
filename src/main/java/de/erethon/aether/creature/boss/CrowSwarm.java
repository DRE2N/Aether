package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.aether.combat.LeshySettings;
import de.erethon.hecate.events.PlayerDodgeEvent;
import de.erethon.spellbook.api.EffectData;
import de.erethon.spellbook.spells.SpellbookBaseSpell;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Crows that fly to a player. Where they arrive they stop a cast, disturb the sight and make attacks miss, until they
 * leave or a roll shakes them off. Whoever rolls right before they arrive is missed by all of them.
 */
final class CrowSwarm implements Listener {

    private static final Key SIGHT = Key.key("aether", "leshy_crows");
    private static final Key CAWS = Key.key("aether", "leshy.crows");
    private static final Key WINGS = Key.key("aether", "leshy.wings");
    private static final String BLINDNESS = "Blindness";
    /** Each of them makes one attack in ten miss. */
    private static final int BLIND_STACKS = 3;
    private static final int FLOCK = 8;
    private static final int CIRCLING = 4;
    /** So many ticks before they arrive a roll makes them miss. */
    private static final int DODGE_TICKS = 12;
    private static final int FLAP_TICKS = 3;
    private static final double SPREAD = 1.6;

    /** They fly to where the player is by then, not to where they were. */
    private static final class Flight {
        private final UUID target;
        private final Location from;
        private final int ticks;
        private final List<ItemDisplay> crows = new ArrayList<>();
        private final List<Vector> offsets = new ArrayList<>();
        private int age;

        private Flight(UUID target, Location from, int ticks) {
            this.target = target;
            this.from = from;
            this.ticks = ticks;
        }
    }

    private static final class Swarm {
        private final List<ItemDisplay> crows = new ArrayList<>();
        private int left;
        private int age;
    }

    private final ActionBoss boss;
    private final int ticks;
    private final List<Flight> flights = new ArrayList<>();
    private final Map<UUID, Swarm> swarms = new HashMap<>();
    private final ItemStack[] wings = {crow("leshy_crow_up"), crow("leshy_crow_down")};

    CrowSwarm(@NotNull ActionBoss boss, @NotNull LeshySettings settings) {
        this.boss = boss;
        ticks = (int) Math.round(settings.crowSeconds() * 20);
        Bukkit.getPluginManager().registerEvents(this, Aether.getInstance());
    }

    private static ItemStack crow(String model) {
        ItemStack item = new ItemStack(Material.PAPER);
        item.editMeta(meta -> meta.setItemModel(new NamespacedKey("aether", model)));
        return item;
    }

    private static @Nullable EffectData blindness() {
        return Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(BLINDNESS);
    }

    private ItemDisplay show(Location place, float size) {
        return place.getWorld().spawn(place, ItemDisplay.class, display -> {
            display.setPersistent(false);
            display.setItemStack(wings[0]);
            display.setViewRange(2);
            display.setTeleportDuration(2);
            display.setBrightness(new Display.Brightness(10, 10));
            display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size, size, size), new Quaternionf()));
        });
    }

    /** @param ticks until they arrive */
    void send(@NotNull Location from, @NotNull Player target, int ticks) {
        if (from.getWorld() != target.getWorld()) return;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Flight flight = new Flight(target.getUniqueId(), from.clone(), Math.max(1, ticks));
        for (int i = 0; i < FLOCK; i++) {
            Vector offset = new Vector(random.nextDouble(-SPREAD, SPREAD), random.nextDouble(-SPREAD / 2, SPREAD), random.nextDouble(-SPREAD, SPREAD));
            flight.offsets.add(offset);
            flight.crows.add(show(from.clone().add(offset), random.nextFloat(0.8f, 1.15f)));
        }
        flights.add(flight);
        play(from, CAWS, 2.5f, 0.8f);
        play(from, WINGS, 1.5f, 0.9f);
    }

    /** To be called every tick with everybody who takes part. */
    void tick(@NotNull Collection<Player> players) {
        for (Flight flight : List.copyOf(flights)) {
            Player target = Bukkit.getPlayer(flight.target);
            if (target == null || !players.contains(target) || target.getWorld() != flight.from.getWorld()) {
                flights.remove(flight);
                flight.crows.forEach(ItemDisplay::remove);
            } else if (++flight.age >= flight.ticks) {
                flights.remove(flight);
                flight.crows.forEach(ItemDisplay::remove);
                disturb(target);
            } else {
                fly(flight, target);
            }
        }
        for (UUID id : List.copyOf(swarms.keySet())) {
            Player player = Bukkit.getPlayer(id);
            Swarm swarm = swarms.get(id);
            if (player == null || !players.contains(player) || --swarm.left <= 0) remove(id);
            else circle(swarm, player);
        }
    }

    private void fly(Flight flight, Player target) {
        double t = (double) flight.age / flight.ticks;
        Vector way = target.getEyeLocation().toVector().subtract(flight.from.toVector());
        Location middle = flight.from.clone().add(way.clone().multiply(t)).add(0, 4 * 1.5 * t * (1 - t), 0);
        middle.setDirection(way.lengthSquared() < 0.01 ? new Vector(0, 0, 1) : way);
        middle.setPitch(0);
        for (int i = 0; i < flight.crows.size(); i++) {
            // They come closer together, so that everybody sees who they are after.
            Vector offset = flight.offsets.get(i).clone().multiply(1 - 0.7 * t);
            offset.setY(offset.getY() + 0.2 * Math.sin((flight.age + 5 * i) * 0.5));
            ItemDisplay crow = flight.crows.get(i);
            crow.teleport(middle.clone().add(offset));
            flap(crow, flight.age + i);
        }
        if (flight.age % 10 == 0) play(middle, WINGS, 1.2f, 1.1f);
    }

    private void flap(ItemDisplay crow, int age) {
        if (age % FLAP_TICKS == 0) crow.setItemStack(wings[age / FLAP_TICKS % 2]);
    }

    private void disturb(Player player) {
        remove(player.getUniqueId());
        SpellbookBaseSpell.stopActing(player);
        Swarm swarm = new Swarm();
        swarm.left = ticks;
        for (int i = 0; i < CIRCLING; i++) {
            ItemDisplay crow = show(player.getEyeLocation(), 0.7f);
            // They see the crows on their screen, and these would be in the way.
            player.hideEntity(Aether.getInstance(), crow);
            swarm.crows.add(crow);
        }
        swarms.put(player.getUniqueId(), swarm);
        circle(swarm, player);
        boss.effects.show(player, SIGHT, ticks);
        EffectData blindness = blindness();
        if (blindness != null) player.addEffect(boss.getBukkitLivingEntity(), blindness, ticks, BLIND_STACKS);
        play(player.getLocation(), CAWS, 1.5f, 1.1f);
    }

    private void circle(Swarm swarm, Player player) {
        int age = swarm.age++;
        for (int i = 0; i < swarm.crows.size(); i++) {
            double angle = age * 0.22 + i * 2 * Math.PI / swarm.crows.size();
            Location place = player.getEyeLocation().add(Math.cos(angle) * 0.9, 0.25 * Math.sin(age * 0.15 + 2 * i), Math.sin(angle) * 0.9);
            place.setDirection(new Vector(-Math.sin(angle), 0, Math.cos(angle)));
            swarm.crows.get(i).teleport(place);
            flap(swarm.crows.get(i), age + i);
        }
        if (age % 30 == 15) play(player.getLocation(), WINGS, 1, 1.2f);
    }

    @EventHandler
    public void onDodge(PlayerDodgeEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        boolean missed = flights.removeIf(flight -> {
            if (!flight.target.equals(id) || flight.ticks - flight.age > DODGE_TICKS) return false;
            flight.crows.forEach(CrowSwarm::scatter);
            return true;
        });
        boolean shaken = swarms.containsKey(id);
        if (shaken) {
            swarms.get(id).crows.forEach(CrowSwarm::scatter);
            remove(id);
        }
        if (missed || shaken) play(player.getLocation(), WINGS, 1.6f, 1.3f);
    }

    private static void scatter(ItemDisplay crow) {
        crow.getWorld().spawnParticle(Particle.SQUID_INK, crow.getLocation(), 3, 0.2, 0.2, 0.2, 0.05);
        crow.remove();
    }

    /** Takes the crows away from somebody who is not there any more. Those that still fly find out by themselves. */
    void free(@NotNull Player player) {
        remove(player.getUniqueId());
    }

    private void remove(UUID id) {
        Swarm swarm = swarms.remove(id);
        if (swarm == null) return;
        swarm.crows.forEach(ItemDisplay::remove);
        Player player = Bukkit.getPlayer(id);
        if (player == null) return;
        boss.effects.hide(player, SIGHT);
        EffectData blindness = blindness();
        if (blindness != null) player.removeEffect(blindness);
    }

    private static void play(Location place, Key sound, float volume, float pitch) {
        place.getWorld().playSound(Sound.sound(sound, Sound.Source.HOSTILE, volume, pitch), place.getX(), place.getY(), place.getZ());
    }

    void clear() {
        flights.forEach(flight -> flight.crows.forEach(ItemDisplay::remove));
        flights.clear();
        List.copyOf(swarms.keySet()).forEach(this::remove);
    }

    void close() {
        clear();
        HandlerList.unregisterAll(this);
    }
}
