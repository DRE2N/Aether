package de.erethon.aether.ai.goals;

import de.erethon.aether.ai.GoalClass;
import de.erethon.aether.ai.tactics.ArcherGoal;
import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.monster.Monster;

public class RangedCrossbowAttackGoal extends AEPathfinderGoal {

    int attackIntervalMin;
    float attackRadiusSquare;

    public RangedCrossbowAttackGoal() {
        goalClass = GoalClass.MOVE;
    }

    @Override
    public Goal get(LivingEntity entity) {
        AetherBaseMob mob = (AetherBaseMob) entity;
        Goal plain = new net.minecraft.world.entity.ai.goal.RangedCrossbowAttackGoal<>(mob, attackIntervalMin, attackRadiusSquare) {
            @Override
            public boolean canUse() {
                return mob.getTactics().firingSpot() == null && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return mob.getTactics().firingSpot() == null && super.canContinueToUse();
            }
        };
        return new ArcherGoal(mob, plain, 1, attackIntervalMin, attackRadiusSquare);
    }

    @Override
    public void load(String[] args) {
        isMonsterOnly = true;
        attackIntervalMin = Integer.parseInt(args[0]);
        attackRadiusSquare = Float.parseFloat(args[1]);
    }
}
