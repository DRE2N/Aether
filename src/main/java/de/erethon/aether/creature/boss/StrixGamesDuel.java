package de.erethon.aether.creature.boss;

import de.erethon.spellbook.aoe.telegraph.Telegraph;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** One of the duels: a sector of the arena, its gladiator, and whoever fights him right now. */
final class StrixGamesDuel {

    final int sector;
    /** Null until he rises out of the sand, or if there is no such creature. */
    @Nullable StrixPorcelainGladiator gladiator;
    /** Who it is up to. They may have fallen. */
    @Nullable UUID duelist;
    /** He is broken, or nobody in the trial cares about him any more. */
    boolean over;
    /** The way for whoever may step in. */
    private @Nullable StrixGamesPlan.Door door;
    private @Nullable Telegraph step;

    StrixGamesDuel(int sector) {
        this.sector = sector;
    }

    /** Lets this player fight, or nobody. The gladiator keeps the health he has left. */
    void give(@Nullable Player player) {
        if (player != null) duelist = player.getUniqueId();
        if (gladiator != null) gladiator.opponent(player);
    }

    /** @return whoever it is up to, or null if they have fallen or are gone */
    @Nullable Player fighter(@NotNull List<Player> standing) {
        return standing.stream().filter(player -> player.getUniqueId().equals(duelist)).findFirst().orElse(null);
    }

    boolean needsSomebody() {
        return !over && gladiator != null && gladiator.opponent() == null;
    }

    @Nullable StrixGamesPlan.Door door() {
        return door;
    }

    /** @param step the blue circle in front of it */
    void open(@NotNull StrixGamesPlan.Door door, @NotNull Telegraph step) {
        this.door = door;
        this.step = step;
    }

    void shut() {
        if (step != null) step.close();
        step = null;
        door = null;
    }
}
