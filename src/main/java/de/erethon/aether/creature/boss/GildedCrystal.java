package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;

/** A crystal that gives the Gilded one of his spells. It stands where it is until somebody destroys it. */
public class GildedCrystal extends FixedMob {

    protected GildedCrystal(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public GildedCrystal(NPCData data, World world) {
        this(data, world, null);
    }

    public GildedCrystal(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
    }

    /** One of his own hands has struck it. */
    void crack(double share) {
        LivingEntity self = getBukkitLivingEntity();
        self.setHealth(Math.max(0, self.getHealth() - getMaxHealth() * share));
        if (!isDeadOrDying()) getModel().getSkeleton().tint();
    }
}
