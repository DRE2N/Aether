package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.LeshySettings;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** The totems of the Leshy around the middle of his arena. As long as one is awake, its strength visibly flows to him. */
final class Totems {

    private static final String TOTEM = "Waldschrat_Totem";
    /** Where one finds no room it goes this much further around, as a share of the way to the next one, or closer to the middle. */
    private static final double[] TURNS = {0, 0.12, -0.12, 0.25, -0.25};
    private static final double[] CLOSER = {1, 0.85, 0.7};
    private static final double CLIMB = 4;
    private static final double WIDTH = 0.9;
    private static final double HEIGHT = 3;
    private static final int FLOW_TICKS = 30;
    private static final int FLOW_GAP = 2;

    private final LeshyBoss boss;
    private final LeshySettings settings;
    private final List<LeshyTotem> totems = new ArrayList<>();
    private int age;

    Totems(@NotNull LeshyBoss boss, @NotNull LeshySettings settings) {
        this.boss = boss;
        this.settings = settings;
    }

    /** All of them are awake. Those that stood there before are gone. */
    void place(@NotNull Location home) {
        clear();
        double turn = ThreadLocalRandom.current().nextDouble(2 * Math.PI), apart = 2 * Math.PI / Math.max(1, settings.totemCount());
        for (int i = 0; i < settings.totemCount(); i++) {
            Location place = room(home, turn + i * apart, apart);
            if (place == null) continue;
            LeshyTotem totem = boss.helper(TOTEM, LeshyTotem.class, place, settings.totem());
            if (totem == null) return;
            totem.serve(boss);
            totems.add(totem);
        }
    }

    private @Nullable Location room(Location home, double angle, double apart) {
        for (double closer : CLOSER) {
            for (double turn : TURNS) {
                double at = angle + turn * apart, away = settings.totemRadius() * closer;
                Location ground = Cover.ground(home.clone().add(Math.cos(at) * away, 0, Math.sin(at) * away), home.getY(), CLIMB, WIDTH);
                if (ground == null || !Cover.hasRoom(ground, WIDTH, HEIGHT)) continue;
                return ground.setDirection(new Vector(-Math.cos(at), 0, -Math.sin(at)));
            }
        }
        return null;
    }

    /** To be called every tick. */
    void tick() {
        totems.removeIf(totem -> totem.isRemoved() || totem.isDeadOrDying());
        if (++age % FLOW_GAP != 0) return;
        double t = (double) (age % FLOW_TICKS) / FLOW_TICKS;
        Location chest = boss.getBukkitEntity().getLocation().add(0, 3, 0);
        for (LeshyTotem totem : totems) {
            if (!totem.isAwake()) continue;
            Location from = totem.getBukkitEntity().getLocation().add(0, 2, 0);
            Location place = from.clone().add(chest.toVector().subtract(from.toVector()).multiply(t));
            place.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, place, 1, 0.1, 0.1, 0.1, 0);
        }
    }

    int awake() {
        return (int) totems.stream().filter(LeshyTotem::isAwake).count();
    }

    /** @return whether there was one to wake */
    boolean wakeOne() {
        List<LeshyTotem> asleep = totems.stream().filter(totem -> !totem.isRemoved() && !totem.isAwake()).toList();
        if (asleep.isEmpty()) return false;
        asleep.get(ThreadLocalRandom.current().nextInt(asleep.size())).wake();
        return true;
    }

    boolean contains(@NotNull Entity entity) {
        return totems.stream().anyMatch(totem -> totem.getUUID().equals(entity.getUniqueId()));
    }

    /** Where they stand, also those that are asleep. */
    List<Location> places() {
        return totems.stream().filter(totem -> !totem.isRemoved()).map(totem -> totem.getBukkitEntity().getLocation()).toList();
    }

    void clear() {
        totems.forEach(LeshyTotem::perish);
        totems.clear();
    }
}
