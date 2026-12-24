package de.erethon.aether.spawning;

import de.erethon.factions.Factions;
import de.erethon.factions.region.deadlands.Brazier;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** What the Dead Lands of Factions mean for hostile mobs: none appear in cleared land, and none like a burning brazier. */
public final class DeadLandsGuard {

    private DeadLandsGuard() {
    }

    /** Whether hostile mobs may not appear here, because the land is cleared or a brazier burns nearby. */
    public static boolean preventsSpawn(@NotNull Location location) {
        return Bukkit.getPluginManager().isPluginEnabled("Factions") && Factions.get().getDeadLandsService().keepsMonstersAway(location);
    }

    /** @return the burning brazier whose light reaches this place, or null */
    public static @Nullable Vec3 lightAt(@NotNull Location location) {
        if (!Bukkit.getPluginManager().isPluginEnabled("Factions")) {
            return null;
        }
        Brazier brazier = Factions.get().getDeadLandsService().lightAt(location);
        return brazier == null ? null : new Vec3(brazier.getX() + 0.5, brazier.getY() + 0.5, brazier.getZ() + 0.5);
    }
}
