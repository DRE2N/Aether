package de.erethon.aether.ai.behavior.conditions;

import de.erethon.aether.ai.behavior.AetherCondition;
import de.erethon.aether.ai.behavior.BehaviorContext;
import de.erethon.aether.ai.tactics.Squad;

/** Whether somebody else of the squad needs help and can be seen. */
public class AllyBelowPercentCondition extends AetherCondition {

    private final double threshold;
    private final double range;

    public AllyBelowPercentCondition(double threshold, double range) {
        this.threshold = threshold;
        this.range = range;
    }

    @Override
    public boolean check(BehaviorContext context) {
        return Squad.around(context.mob(), range).stream().anyMatch(ally -> ally != context.mob()
                && ally.getHealth() * 100 < ally.getMaxHealth() * threshold && context.mob().getSensing().hasLineOfSight(ally));
    }
}
