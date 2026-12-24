package de.erethon.aether.ai.goals;

import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;

/** Strolls back towards the mob's home, but not while a brazier burns there. */
public final class TowardsHomeGoal extends MoveTowardsRestrictionGoal {

    private final AetherBaseMob mob;

    public TowardsHomeGoal(AetherBaseMob mob, double speed) {
        super(mob, speed);
        this.mob = mob;
    }

    @Override
    public boolean canUse() {
        return !mob.isWithinHome() && !mob.isHomeLit() && super.canUse();
    }
}
