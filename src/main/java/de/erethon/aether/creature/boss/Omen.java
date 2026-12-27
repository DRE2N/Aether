package de.erethon.aether.creature.boss;

import net.kyori.adventure.bossbar.BossBar;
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

    private final BossBar bar = BossBar.bossBar(Component.empty(), 1, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
    private final Set<UUID> viewers = new HashSet<>();
    private boolean shown;

    /** @param share how much time is left, from 0 to 1 */
    public void show(@NotNull Component text, double share) {
        shown = true;
        bar.name(text);
        bar.progress((float) Math.clamp(share, 0, 1));
    }

    public void hide() {
        shown = false;
    }

    /** To be called once per tick with everybody who takes part. */
    void tick(Collection<Player> players) {
        Set<UUID> present = new HashSet<>();
        if (shown) for (Player player : players) {
            present.add(player.getUniqueId());
            if (viewers.add(player.getUniqueId())) player.showBossBar(bar);
        }
        viewers.removeIf(id -> {
            if (present.contains(id)) return false;
            Player player = Bukkit.getPlayer(id);
            if (player != null) player.hideBossBar(bar);
            return true;
        });
    }

    void close() {
        hide();
        tick(Set.of());
    }
}
