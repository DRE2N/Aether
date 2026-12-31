package de.erethon.aether.creature.orc;

import de.erethon.aether.creature.NPCData;
import de.erethon.aether.creature.RangedFighter;
import de.erethon.aether.creature.moves.KeepAwayGoal;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.World;

/** Stays behind the warriors of his tribe, heals them and sends the spirit of his staff at their opponents. */
public class OrcShaman extends Orc implements RangedFighter {

    protected OrcShaman(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public OrcShaman(NPCData data, World world) {
        this(data, world, null);
    }

    public OrcShaman(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
        goalSelector.addGoal(1, new KeepAwayGoal(this));
    }
}
