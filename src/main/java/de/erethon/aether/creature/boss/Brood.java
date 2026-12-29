package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.BroodSettings;
import net.minecraft.world.entity.Entity;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** The eggs of the Broodmother in their nests, and what has hatched from them. */
final class Brood {

    private static final String EGG = "Broodmother_Egg";
    private static final String SPIDERLING = "Broodmother_Spiderling";

    private final ActionBoss mother;
    private final BroodSettings settings;
    /** A place for an egg in one of the nests. */
    private record Spot(int nest, int number) {
    }

    private final Map<BroodEgg, Spot> eggs = new LinkedHashMap<>();
    private final List<Spiderling> hatched = new ArrayList<>();

    Brood(@NotNull ActionBoss mother, @NotNull BroodSettings settings) {
        this.mother = mother;
        this.settings = settings;
    }

    /** A free place in the nest with the fewest eggs, or null if all of them are full. */
    private @Nullable Spot free() {
        List<Spot> free = new ArrayList<>();
        int fewest = BroodMoves.EGGS_PER_CLUTCH;
        for (int nest = 0; nest < BroodMoves.CLUTCHES.size(); nest++) {
            int here = nest, count = (int) eggs.values().stream().filter(spot -> spot.nest == here).count();
            if (count > fewest || count == BroodMoves.EGGS_PER_CLUTCH) continue;
            if (count < fewest) free.clear();
            fewest = count;
            for (int number = 0; number < BroodMoves.EGGS_PER_CLUTCH; number++) if (!eggs.containsValue(new Spot(nest, number))) free.add(new Spot(nest, number));
        }
        return free.isEmpty() ? null : free.get(ThreadLocalRandom.current().nextInt(free.size()));
    }

    void lay(int count) {
        for (int i = 0; i < count; i++) {
            Spot spot = free();
            if (spot == null) return;
            Location place = BroodMoves.eggs(BroodMoves.at(mother.home(), BroodMoves.CLUTCHES.get(spot.nest), BroodMoves.CLUTCH_RADIUS)).get(spot.number);
            BroodEgg egg = mother.helper(EGG, BroodEgg.class, place, settings.eggHealth());
            if (egg == null) return;
            eggs.put(egg, spot);
            egg.appear();
        }
    }

    /** @param ripens whether time passes for the eggs */
    void tick(@NotNull List<Player> players, boolean ripens) {
        eggs.keySet().removeIf(egg -> egg.isRemoved() || egg.isDeadOrDying());
        hatched.removeIf(small -> small.isRemoved() || small.isDeadOrDying());
        hatched.forEach(small -> small.hunt(mother, players));
        if (!ripens) return;
        for (BroodEgg egg : List.copyOf(eggs.keySet())) {
            boolean full = !hatched.isEmpty() && hatched.size() + settings.hatchlings() > settings.atMost();
            if (!egg.ripen(settings.ripenTicks()) || full) continue;
            Location place = egg.getBukkitEntity().getLocation();
            egg.burst();
            eggs.remove(egg);
            hatch(place, settings.hatchlings());
        }
    }

    void hatch(@NotNull Location place, int count) {
        for (int i = 0; i < count && hatched.size() < settings.atMost(); i++) {
            Spiderling small = mother.helper(SPIDERLING, Spiderling.class, place.clone().add(0, 0.4, 0), settings.hatchlingHealth());
            if (small != null) hatched.add(small);
        }
    }

    /**
     * Destroys the eggs around a place.
     *
     * @return where they were
     */
    List<Location> crush(@NotNull Location middle, double radius) {
        List<Location> crushed = new ArrayList<>();
        for (BroodEgg egg : List.copyOf(eggs.keySet())) {
            Location place = egg.getBukkitEntity().getLocation();
            if (egg.isRemoved() || Math.hypot(place.getX() - middle.getX(), place.getZ() - middle.getZ()) > radius) continue;
            egg.burst();
            eggs.remove(egg);
            crushed.add(place);
        }
        return crushed;
    }

    /** @return the share of the time that is left until something hatches, or -1 if nothing knocks yet */
    double knocking() {
        return eggs.keySet().stream().filter(BroodEgg::isKnocking).mapToDouble(egg -> (double) egg.left(settings.ripenTicks()) / BroodMoves.KNOCKS).min().orElse(-1);
    }

    boolean contains(@NotNull UUID entity) {
        return eggs.keySet().stream().anyMatch(egg -> egg.getUUID().equals(entity)) || hatched.stream().anyMatch(small -> small.getUUID().equals(entity));
    }

    /** All of it dies with the mother. */
    void perish() {
        eggs.keySet().stream().filter(egg -> !egg.isRemoved()).toList().forEach(BroodEgg::burst);
        hatched.forEach(Spiderling::perish);
        eggs.clear();
        hatched.clear();
    }

    /** It is gone at once. */
    void clear() {
        for (BroodEgg egg : eggs.keySet()) if (!egg.isRemoved()) egg.remove(Entity.RemovalReason.DISCARDED);
        for (Spiderling small : hatched) if (!small.isRemoved()) small.remove(Entity.RemovalReason.DISCARDED);
        eggs.clear();
        hatched.clear();
    }
}
