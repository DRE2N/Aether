package de.erethon.aether.ai.behavior.actions;

import de.erethon.aether.ai.behavior.AetherAction;
import de.erethon.aether.ai.behavior.BehaviorContext;
import de.erethon.aether.ai.tactics.Squad;

/** Makes the mob faster and stronger for a while, or everybody of its squad around it. */
public class EnrageAction extends AetherAction {

    private final int ticks;
    private final double range;

    /** @param range 0 for only the mob itself */
    public EnrageAction(int ticks, double range) {
        this.ticks = ticks;
        this.range = range;
    }

    @Override
    public void execute(BehaviorContext context) {
        if (range > 0) Squad.enrageAround(context.mob(), range, ticks);
        else context.mob().getTactics().enrage(ticks);
    }
}
