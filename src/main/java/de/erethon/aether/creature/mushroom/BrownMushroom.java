package de.erethon.aether.creature.mushroom;

import de.erethon.aether.creature.NPCData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.World;

/** Fights up close with a fist below a hard cap. Its other arm ends in threads that pull and hold people. */
public class BrownMushroom extends CaveMushroom {

    /** Length of the blow. */
    private static final int BLOW_TICKS = 24;
    /** From its middle to the front of its fist. */
    private static final double REACH = 1.5;
    private static final double REACH_HEIGHT = 1.8;

    private int struckAt = -BLOW_TICKS;

    protected BrownMushroom(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public BrownMushroom(NPCData data, World world) {
        this(data, world, null);
    }

    public BrownMushroom(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
        fightWith(new BrownMushroomGoal(this));
    }

    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        return distanceOnGround(target) <= REACH * size() + target.getBbWidth() / 2 && Math.abs(target.getY() - getY()) <= REACH_HEIGHT * size();
    }

    /** The fist comes down at the end of the windup. */
    @Override
    public void onAttackWindup() {
        struckAt = tickCount;
        play("attack", 2);
    }

    @Override
    public void playAttackAnimation() {
        // Usually it has already begun with the windup.
        if (tickCount - struckAt > BLOW_TICKS) onAttackWindup();
    }
}
