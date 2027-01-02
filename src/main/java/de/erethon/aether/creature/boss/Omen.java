package de.erethon.aether.creature.boss;

import de.erethon.hecate.ui.OmenBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A line with a bar at the top of the screen that says what is about to happen in a fight, and when. Without hints it only
 * says what {@link #state} is given, so that players have to find out themselves how a fight works.
 */
public final class Omen {

    private final boolean hints;
    private final OmenBar bar = new OmenBar();
    /** For players who have to do something else than the others. */
    private final Map<UUID, OmenBar> own = new HashMap<>();
    private final Set<UUID> told = new HashSet<>();
    private final Set<UUID> viewers = new HashSet<>();
    private boolean shown;

    /** @param hints whether players are told what to do */
    public Omen(boolean hints) {
        this.hints = hints;
    }

    public boolean hasHints() {
        return hints;
    }

    /**
     * A hint for everybody.
     *
     * @param share how much time is left, from 0 to 1
     */
    public void show(@NotNull Component text, @NotNull OmenBar.Mood mood, double share) {
        if (hints) state(text, mood, share);
    }

    /** Shown without hints as well. Only for what gives nothing away and cannot be seen in the fight, such as the time left. */
    public void state(@NotNull Component text, @NotNull OmenBar.Mood mood, double share) {
        shown = true;
        bar.update(text, mood, share);
    }

    /** A hint that one player reads instead of what the others see. Only lasts for this tick, so it has to be said again. */
    public void tell(@NotNull Player player, @NotNull Component text, @NotNull OmenBar.Mood mood, double share) {
        if (!hints) return;
        told.add(player.getUniqueId());
        own.computeIfAbsent(player.getUniqueId(), id -> new OmenBar()).update(text, mood, share);
    }

    public void hide() {
        shown = false;
    }

    /** To be called once per tick with everybody who takes part. */
    void tick(Collection<Player> players) {
        Set<UUID> present = new HashSet<>();
        for (Player player : players) {
            UUID id = player.getUniqueId();
            if (told.contains(id)) {
                if (viewers.remove(id)) bar.hide(player);
                own.get(id).show(player);
            } else if (shown) {
                present.add(id);
            }
        }
        own.entrySet().removeIf(entry -> {
            boolean stays = told.contains(entry.getKey()) && players.stream().anyMatch(player -> player.getUniqueId().equals(entry.getKey()));
            Player player = stays ? null : Bukkit.getPlayer(entry.getKey());
            if (player != null) entry.getValue().hide(player);
            return !stays;
        });
        for (Player player : players) {
            if (!present.contains(player.getUniqueId())) continue;
            viewers.add(player.getUniqueId());
            bar.show(player);
        }
        viewers.removeIf(id -> {
            if (present.contains(id)) return false;
            Player player = Bukkit.getPlayer(id);
            if (player != null) bar.hide(player);
            return true;
        });
        told.clear();
    }

    void close() {
        hide();
        tick(Set.of());
    }
}
