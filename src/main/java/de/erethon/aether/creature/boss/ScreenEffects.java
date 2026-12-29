package de.erethon.aether.creature.boss;

import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The screen effects of one fight. Whoever joins sees what the others see, and whoever leaves gets their own sight back.
 */
public final class ScreenEffects {

    /** What everybody should see, with the ticks that are left, or -1 for as long as nobody hides it. */
    private final Map<Key, Integer> shown = new LinkedHashMap<>();
    /** What only one of them sees, in the same way. */
    private final Map<UUID, Map<Key, Integer>> own = new HashMap<>();
    private final Map<UUID, Set<Key>> seen = new HashMap<>();

    public void show(@Nullable Key effect) {
        if (effect != null) shown.put(effect, -1);
    }

    public void show(@Nullable Key effect, int ticks) {
        if (effect != null) shown.put(effect, ticks);
    }

    public void hide(@Nullable Key effect) {
        if (effect != null) shown.remove(effect);
    }

    /** Only this player sees it. */
    public void show(Player player, @Nullable Key effect, int ticks) {
        if (effect != null) own.computeIfAbsent(player.getUniqueId(), id -> new LinkedHashMap<>()).put(effect, ticks);
    }

    public void hide(Player player, @Nullable Key effect) {
        Map<Key, Integer> effects = own.get(player.getUniqueId());
        if (effects != null) effects.remove(effect);
    }

    /** To be called once per tick, after everything has been shown and hidden. */
    public void tick(Collection<Player> players) {
        Set<UUID> present = new HashSet<>();
        for (Player player : players) {
            present.add(player.getUniqueId());
            Set<Key> before = seen.computeIfAbsent(player.getUniqueId(), id -> new HashSet<>());
            // The new ones come first, or the plain world would flash up in between.
            Set<Key> wanted = new LinkedHashSet<>(shown.keySet());
            wanted.addAll(own.getOrDefault(player.getUniqueId(), Map.of()).keySet());
            for (Key effect : wanted) if (before.add(effect)) player.postEffects().add(effect);
            before.removeIf(effect -> {
                if (wanted.contains(effect)) return false;
                player.postEffects().remove(effect);
                return true;
            });
        }
        for (UUID id : List.copyOf(seen.keySet())) if (!present.contains(id)) forget(id);
        age(shown);
        own.keySet().retainAll(present);
        own.values().forEach(ScreenEffects::age);
    }

    private static void age(Map<Key, Integer> effects) {
        for (Key effect : List.copyOf(effects.keySet())) {
            int left = effects.get(effect);
            if (left > 1) effects.put(effect, left - 1);
            else if (left >= 0) effects.remove(effect);
        }
    }

    public void close() {
        shown.clear();
        own.clear();
        for (UUID id : List.copyOf(seen.keySet())) forget(id);
    }

    private void forget(UUID id) {
        Set<Key> effects = seen.remove(id);
        Player player = Bukkit.getPlayer(id);
        if (player != null) effects.forEach(effect -> player.postEffects().remove(effect));
    }
}
