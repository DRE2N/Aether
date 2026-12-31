package de.erethon.aether.ai.behavior.conditions;

import de.erethon.aether.ai.behavior.AetherCondition;
import de.erethon.aether.ai.behavior.BehaviorContext;
import net.minecraft.world.entity.LivingEntity;

/** Whether the target stands about as high as the mob. */
public class TargetHeightLtCondition extends AetherCondition {

    private final double most;

    public TargetHeightLtCondition(double most) {
        this.most = most;
    }

    @Override
    public boolean check(BehaviorContext context) {
        LivingEntity target = context.target();
        return target != null && Math.abs(target.getY() - context.mob().getY()) < most;
    }
}
