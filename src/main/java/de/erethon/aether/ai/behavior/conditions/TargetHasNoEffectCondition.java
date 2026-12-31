package de.erethon.aether.ai.behavior.conditions;

import de.erethon.aether.ai.behavior.AetherCondition;
import de.erethon.aether.ai.behavior.BehaviorContext;
import net.minecraft.world.entity.LivingEntity;

public class TargetHasNoEffectCondition extends AetherCondition {

    private final String effect;

    public TargetHasNoEffectCondition(String effect) {
        this.effect = effect;
    }

    @Override
    public boolean check(BehaviorContext context) {
        LivingEntity target = context.target();
        return target != null && ((org.bukkit.entity.LivingEntity) target.getBukkitEntity()).getEffects().stream()
                .noneMatch(active -> active.data.getId().equalsIgnoreCase(effect));
    }
}
