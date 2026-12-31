package de.erethon.aether.ai.goals;

import de.erethon.aether.ai.GoalClass;
import de.erethon.aether.ai.goals.custom.KeepAwayGoalImpl;
import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/** For mobs that fight from behind with something else than a bow. Groups treat them like archers. */
public class KeepAwayGoal extends AEPathfinderGoal {

    private double closest = 5.5;
    private double farthest = 12;

    public KeepAwayGoal() {
        goalClass = GoalClass.MOVE;
    }

    @Override
    public Goal get(LivingEntity entity) {
        return new KeepAwayGoalImpl((AetherBaseMob) entity, closest, farthest);
    }

    @Override
    public void load(String[] args) {
        if (args.length >= 1) closest = Double.parseDouble(args[0]);
        if (args.length >= 2) farthest = Double.parseDouble(args[1]);
    }
}
