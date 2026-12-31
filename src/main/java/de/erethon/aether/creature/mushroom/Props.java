package de.erethon.aether.creature.mushroom;

import com.magmaguy.freeminecraftmodels.customentity.ModeledEntity;
import com.magmaguy.freeminecraftmodels.dataconverter.FileModelConverter;
import de.erethon.aether.Aether;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.scheduler.BukkitRunnable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** A model without a body that belongs to an attack and goes on even if its mushroom is dead by then. */
abstract class Props extends BukkitRunnable {

    /** How far below somebody in the air the ground may be. */
    private static final double DEEPEST = 3;

    protected final @NotNull CaveMushroom owner;
    protected @NotNull Location place;
    protected int age;
    private final @Nullable ModeledEntity model;
    private boolean ends;

    /** @param first the animation that it begins with, or null for the usual one */
    Props(@NotNull CaveMushroom owner, @NotNull String id, @NotNull Location place, @Nullable String first) {
        this.owner = owner;
        this.place = place;
        if (FileModelConverter.getConvertedFileModels().containsKey(id)) {
            model = new ModeledEntity(id, place.clone());
            model.setTickedByOwner(true);
            model.setIntangible(true);
            model.setScaleModifier(owner.size());
            model.spawn(place.clone());
            model.getSkeleton().getSkeletonWatchers().refresh();
            if (first != null) play(first);
        } else {
            model = null;
            Aether.log("There is no model " + id + ", so nobody sees that part of an attack.");
        }
        runTaskTimer(Aether.getInstance(), 1, 1);
    }

    /** @return false if it is over */
    abstract boolean live();

    /** It is about to disappear. */
    void onEnd() {
    }

    @Override
    public final void run() {
        boolean shown = model != null && !model.isRemoved();
        if (shown) model.tick();
        if (ends) {
            if (!shown) cancel();
            return;
        }
        age++;
        if (!live()) end(true);
    }

    /** @param slowly with the animation for that */
    final void end(boolean slowly) {
        if (ends) return;
        ends = true;
        onEnd();
        if (model == null) return;
        if (slowly && model.hasAnimation("death")) model.removeWithDeathAnimation();
        else model.removeModel();
    }

    private void play(String animation) {
        if (model != null && model.hasAnimation(animation)) model.getAnimationComponent().playAnimation(animation, false, 0);
    }

    void move(Location to) {
        place = to;
        if (model != null) model.setSpawnLocation(to.clone());
    }

    /** @return the ground at or below that place, or null if there is none */
    static @Nullable Vec3 ground(@NotNull LivingEntity mob, @NotNull Vec3 place) {
        Vec3 from = place.add(0, 0.5, 0);
        if (!mob.level().hasChunkAt(BlockPos.containing(from))) return null;
        var hit = mob.level().clip(new ClipContext(from, from.subtract(0, DEEPEST + 0.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
    }
}
