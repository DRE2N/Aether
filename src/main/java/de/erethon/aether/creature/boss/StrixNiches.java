package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.StrixSettings;
import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.world.entity.Entity;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** The porcelain figures in the walls of the hall she is in. Most of them only stand there, but nobody can tell which. */
final class StrixNiches {

    private final StrixBoss her;
    private final StrixSettings.Guardians settings;
    private final Map<Integer, AetherBaseMob> figures = new HashMap<>();

    StrixNiches(@NotNull StrixBoss her, @NotNull StrixSettings.Guardians settings) {
        this.her = her;
        this.settings = settings;
    }

    void fill(@NotNull Location middle) {
        clear();
        for (int angle : StrixHalls.NICHES) {
            boolean bailiff = isBailiff(angle);
            AetherBaseMob figure = her.place(bailiff ? "Strix_Bailiff" : "Strix_Figurine", AetherBaseMob.class, StrixHalls.at(middle, angle, StrixHalls.NICHE_RADIUS), bailiff ? settings.bailiffHealth() : settings.figurineHealth());
            if (figure != null) figures.put(angle, figure);
        }
    }

    /** The two that wake stand opposite each other, and beside each stands one of the other kind. */
    private static boolean isBailiff(int angle) {
        return angle == StrixHalls.BAILIFF || angle == 225 || angle == 315;
    }

    /** Null if the figure is missing or cannot fight. */
    @Nullable StrixGuardian guardian(int angle) {
        return figures.get(angle) instanceof StrixGuardian guardian ? guardian : null;
    }

    void clear() {
        for (AetherBaseMob figure : figures.values()) {
            her.dismiss(figure);
            if (!figure.isRemoved()) figure.remove(Entity.RemovalReason.DISCARDED);
        }
        figures.clear();
    }
}
