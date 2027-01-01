package de.erethon.aether.creature.boss;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** What thorns do to a raised shield: it costs energy, and the arm needs a moment before it can raise it again. */
final class ShieldStrain {

    /** How long the shield stays down if all of the energy is lost at once. */
    private static final int LONGEST_TICKS = 100;

    private ShieldStrain() {
    }

    /**
     * Does nothing to players who do not block.
     *
     * @param share of their most energy that it costs, from 0 to 1
     */
    static void strain(@NotNull Player player, double share) {
        // Bukkit only calls it blocking after a few ticks.
        boolean raised = player.getActiveItem().getType() == Material.SHIELD;
        if (share <= 0 || !raised && !player.isBlocking()) return;
        player.setEnergy(left(player.getEnergy(), player.getMaxEnergy(), share));
        player.setCooldown(Material.SHIELD, downTicks(share));
        player.clearActiveItem();
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_SHIELD_BREAK, SoundCategory.HOSTILE, 1, 0.7f);
    }

    static int left(int energy, int most, double share) {
        return Math.max(0, energy - (int) Math.round(most * share));
    }

    static int downTicks(double share) {
        return (int) Math.round(LONGEST_TICKS * Math.min(1, share));
    }
}
