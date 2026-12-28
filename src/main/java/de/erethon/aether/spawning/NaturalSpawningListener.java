package de.erethon.aether.spawning;

import de.erethon.papyrus.events.PreCategorySpawnEvent;
import net.minecraft.world.entity.MobCategory;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Monsters do not appear at random places. {@link MobCamps} takes care of them. */
public class NaturalSpawningListener implements Listener {

    @EventHandler
    private void onSpawnForCategory(PreCategorySpawnEvent event) {
        if (event.getMobCategory() == MobCategory.MONSTER) event.setShouldAbortVanillaLogic(true);
    }
}
