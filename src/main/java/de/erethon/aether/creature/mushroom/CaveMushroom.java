package de.erethon.aether.creature.mushroom;

import de.erethon.aether.creature.NPCData;
import de.erethon.aether.creature.moves.MovesetMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.World;

/** A walking mushroom of the caves. The brown ones hold people, so that the red ones can poison them. */
abstract class CaveMushroom extends MovesetMob {

    protected CaveMushroom(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    protected CaveMushroom(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
    }
}
