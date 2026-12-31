package de.erethon.aether.ai.behavior.conditions;

import de.erethon.aether.ai.behavior.AetherCondition;
import de.erethon.aether.ai.behavior.BehaviorContext;
import net.minecraft.world.entity.LivingEntity;

/** Whether the mob can and may go to its target. */
public class TargetReachableCondition extends AetherCondition {

    @Override
    public boolean check(BehaviorContext context) {
        LivingEntity target = context.target();
        return target != null && !context.mob().getTactics().isOutOfReach() && context.mob().mayGoTo(target.position());
    }
}
