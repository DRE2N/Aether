package de.erethon.aether.creature.boss;

import de.erethon.hecate.ui.OmenBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** A line with a bar at the top of the screen that says what is about to happen in a fight, and when. */
public final class Omen {

    private final OmenBar bar = new OmenBar();
    private final Set<UUID> viewers = new HashSet<>();
    private boolean shown;

    /** @param share how much time is left, from 0 to 1 */
    public void show(@NotNull Component text, @NotNull OmenBar.Mood mood, double share) {
        shown = true;
        bar.update(text, mood, share);
    }

    public void hide() {
        shown = false;
    }

    /** To be called once per tick with everybody who takes part. */
    void tick(Collection<Player> players) {
        Set<UUID> present = new HashSet<>();
        if (shown) for (Player player : players) {
            present.add(player.getUniqueId());
            viewers.add(player.getUniqueId());
            bar.show(player);
        }
        viewers.removeIf(id -> {
            if (present.contains(id)) return false;
            Player player = Bukkit.getPlayer(id);
            if (player != null) bar.hide(player);
            return true;
        });
    }

    void close() {
        hide();
        tick(Set.of());
    }
}
