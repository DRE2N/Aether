package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.hecate.Hecate;
import de.erethon.hecate.ui.EntityStatusDisplay;
import de.erethon.spellbook.spells.vfx.SkillLook;
import de.erethon.spellbook.spells.vfx.SkillModel;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.List;

/** What players see and hear before something happens to them. */
public final class Cues {

    private static final double RANGE = 24;
    private static final double SHOUT_RANGE = 32;
    private static final int SHOUT_TICKS = 40;

    private Cues() {
    }

    static List<Player> viewers(AetherBaseMob mob, double range) {
        var entity = mob.getBukkitEntity();
        return entity.getTrackedBy().stream().filter(viewer -> viewer.canSee(entity)
                && viewer.getLocation().distanceSquared(entity.getLocation()) <= range * range && QxlInstanceScope.canInteract(mob, viewer)).toList();
    }

    static void windup(AetherBaseMob mob, Sound sound, float pitch) {
        List<Player> viewers = viewers(mob, RANGE);
        viewers.forEach(viewer -> viewer.playSound(mob.getBukkitEntity(), sound, 0.9f, pitch));
        if (!viewers.isEmpty()) flash(mob);
    }

    /** A short flash above the head right before an attack. */
    public static void flash(AetherBaseMob mob) {
        Location head = mob.getBukkitEntity().getLocation().add(0, mob.getBbHeight() + 0.1, 0);
        SkillModel.pop(new SkillLook(mob.getBukkitLivingEntity(), true), head, "vanguard", "flare", 0.2f, 0.7f, 8);
    }

    static void sound(AetherBaseMob mob, Sound sound, float volume, float pitch) {
        for (Player viewer : viewers(mob, SHOUT_RANGE)) viewer.playSound(mob.getBukkitEntity(), sound, volume, pitch);
    }

    /** Shows a few words right above the name of a mob for a moment. */
    static void shout(AetherBaseMob mob, String key) {
        EntityStatusDisplay nameplate = Hecate.getInstance().getStatusDisplayManager().getStatusDisplay(mob.getBukkitLivingEntity());
        if (nameplate != null) nameplate.shout(Component.translatable(key), SHOUT_TICKS);
    }
}
