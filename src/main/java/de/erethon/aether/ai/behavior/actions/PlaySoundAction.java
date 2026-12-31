package de.erethon.aether.ai.behavior.actions;

import de.erethon.aether.ai.behavior.AetherAction;
import de.erethon.aether.ai.behavior.BehaviorContext;
import org.bukkit.SoundCategory;

public class PlaySoundAction extends AetherAction {

    private final String sound;
    private final float volume;
    private final float pitch;

    public PlaySoundAction(String sound, float volume, float pitch) {
        this.sound = sound;
        this.volume = volume;
        this.pitch = pitch;
    }

    @Override
    public void execute(BehaviorContext context) {
        var mob = context.mob().getBukkitLivingEntity();
        mob.getWorld().playSound(mob, sound, SoundCategory.HOSTILE, volume, pitch);
    }
}
