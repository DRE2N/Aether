package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Brings everybody from the upper halls back to the library, which has the only door. She is gone by then, so this has to
 * take care of itself.
 */
final class StrixEpilogue extends BukkitRunnable {

    private final StrixHalls halls;
    private final ScreenEffects effects = new ScreenEffects();
    private int wait;
    private int closing = -1;

    private StrixEpilogue(StrixHalls halls, int wait) {
        this.halls = halls;
        this.wait = wait;
    }

    /** @param wait ticks until she would have blinked */
    static void begin(@NotNull StrixHalls halls, int wait) {
        if (Aether.getInstance().isEnabled()) new StrixEpilogue(halls, wait).runTaskTimer(Aether.getInstance(), 1, 1);
    }

    @Override
    public void run() {
        if (!halls.isLoaded()) {
            cancel();
            return;
        }
        if (--wait > 0) return;
        List<Player> above = halls.everybody().stream().filter(player -> halls.isAbove(player.getLocation())).toList();
        if (closing < 0) {
            // A new one has already taken over, or there is nobody left to help.
            if (above.isEmpty() || isShePresent()) {
                cancel();
                return;
            }
            if (!StrixBlink.canBegin(halls.world().getGameTime())) return;
        }
        if (++closing == 0) effects.show(StrixBlink.LIDS, StrixBlink.TICKS);
        if (closing == StrixBlink.DARK_AT) halls.bring(above, StrixHalls.LIBRARY);
        effects.tick(halls.everybody());
        if (closing <= StrixBlink.TICKS) return;
        effects.close();
        cancel();
    }

    private boolean isShePresent() {
        return halls.world().getEntities().stream().anyMatch(entity -> ((CraftEntity) entity).getHandle() instanceof StrixBoss her && her.isAlive() && halls.contains(entity.getLocation()));
    }
}
