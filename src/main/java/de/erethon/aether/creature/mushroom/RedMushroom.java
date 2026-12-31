package de.erethon.aether.creature.mushroom;

import de.erethon.aether.creature.NPCData;
import de.erethon.aether.creature.RangedFighter;
import de.erethon.aether.creature.moves.KeepAwayGoal;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.World;

/** Keeps away from everybody and throws pods full of poison, which grow in its arms. */
public class RedMushroom extends CaveMushroom implements RangedFighter {

    protected RedMushroom(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public RedMushroom(NPCData data, World world) {
        this(data, world, null);
    }

    public RedMushroom(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
        fightWith(new RedMushroomGoal(this));
        goalSelector.addGoal(1, new KeepAwayGoal(this));
    }

    /** Its animation called attack is the throw, which the goal plays. */
    @Override
    public void playAttackAnimation() {
    }
}
