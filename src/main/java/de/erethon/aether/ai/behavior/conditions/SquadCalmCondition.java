package de.erethon.aether.ai.behavior.conditions;

import de.erethon.aether.ai.behavior.AetherCondition;
import de.erethon.aether.ai.behavior.BehaviorContext;
import de.erethon.aether.ai.tactics.Squad;
import de.erethon.aether.creature.AetherBaseMob;

import java.util.List;

/** Whether enough of the squad fight to make them furious, and nobody has done or is doing that already. */
public class SquadCalmCondition extends AetherCondition {

    private final int fighting;
    private final double range;

    public SquadCalmCondition(int fighting, double range) {
        this.fighting = fighting;
        this.range = range;
    }

    @Override
    public boolean check(BehaviorContext context) {
        List<AetherBaseMob> around = Squad.around(context.mob(), range);
        return around.stream().filter(member -> member.getTarget() != null).count() >= fighting
                && around.stream().noneMatch(member -> member.getTactics().isFurious() || member.isCalling());
    }
}
