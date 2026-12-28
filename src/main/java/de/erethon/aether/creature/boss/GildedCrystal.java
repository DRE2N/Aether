package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.ModelledMob;
import de.erethon.aether.creature.NPCData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.bukkit.World;
import org.jetbrains.annotations.Nullable;

/** A crystal that gives the Gilded one of his spells. It stands where it is until somebody destroys it. */
public class GildedCrystal extends ModelledMob {

    private @Nullable Vec3 place;

    protected GildedCrystal(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public GildedCrystal(NPCData data, World world) {
        this(data, world, null);
    }

    public GildedCrystal(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        clearAllAIGoals();
        place = position();
        if (getModel().hasAnimation("rise")) getModel().getAnimationComponent().playAnimation("rise", false, 0);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    /** Nothing moves it, whatever hits it. */
    @Override
    public void tick() {
        super.tick();
        if (isDeadOrDying() || isRemoved() || place == null) return;
        setDeltaMovement(0, 0, 0);
        setPos(place);
    }
}
