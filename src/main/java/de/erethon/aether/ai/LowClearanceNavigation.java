package de.erethon.aether.ai;

import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.jetbrains.annotations.NotNull;

/** Finds ways for somebody tall who only needs {@link AetherBaseMob#clearance()} above the ground, such as below trees. */
public class LowClearanceNavigation extends GroundPathNavigation {

    public LowClearanceNavigation(@NotNull AetherBaseMob mob, @NotNull Level level) {
        super(mob, level);
    }

    @Override
    protected @NotNull PathFinder createPathFinder(int maxVisitedNodes) {
        nodeEvaluator = new WalkNodeEvaluator() {
            @Override
            public void prepare(@NotNull PathNavigationRegion region, @NotNull Mob mob) {
                super.prepare(region, mob);
                entityHeight = Mth.floor(((AetherBaseMob) mob).clearance() + 1);
            }
        };
        return new PathFinder(nodeEvaluator, maxVisitedNodes);
    }
}
