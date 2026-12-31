package de.erethon.aether.creature.mushroom;

import de.erethon.aether.creature.moves.MoveGoal;
import org.bukkit.Sound;

import java.util.List;

abstract class MushroomGoal extends MoveGoal<CaveMushroom, MushroomMove> {

    MushroomGoal(CaveMushroom mob, int pause, MushroomMove... moves) {
        super(mob, pause, List.of(moves));
    }

    @Override
    protected void soundStagger() {
        mob.sound(Sound.BLOCK_FUNGUS_BREAK, 1.4f, 0.6f);
    }
}
