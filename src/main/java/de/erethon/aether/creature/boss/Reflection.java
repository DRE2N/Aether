package de.erethon.aether.creature.boss;

import com.magmaguy.freeminecraftmodels.customentity.ModeledEntity;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** A body that hangs upside down below the feet of a boss, as if the ground were water. Nobody can touch it. */
public final class Reflection {

    private static final int FADE_TICKS = 5;
    private static final double MOVING = 0.0004;

    private @Nullable ModeledEntity model;
    private @Nullable Location last;
    private boolean leaving;

    void show(@NotNull String id, @NotNull Location place, double scale) {
        close();
        model = new ModeledEntity(id, place);
        model.setTickedByOwner(true);
        model.setIntangible(true);
        model.setUpsideDown(true);
        model.setScaleModifier(scale);
        model.spawn(last == null ? place : last);
        model.getSkeleton().getSkeletonWatchers().refresh();
        leaving = false;
    }

    /**
     * @param above where the boss stands
     * @param floor height of the ground
     */
    void tick(@NotNull Location above, double floor) {
        Location place = above.clone();
        place.setY(2 * floor - above.getY());
        double moved = last == null || last.getWorld() != place.getWorld() ? 0 : Math.pow(place.getX() - last.getX(), 2) + Math.pow(place.getZ() - last.getZ(), 2);
        last = place;
        if (model == null) return;
        if (model.isRemoved()) {
            model = null;
            return;
        }
        if (!leaving) {
            model.setSpawnLocation(place);
            String wanted = moved > MOVING ? "walk" : "idle";
            var animations = model.getAnimationComponent();
            if (!animations.isBusy() && !animations.getAnimationManager().getCurrentType().name().equalsIgnoreCase(wanted)) animations.playAnimation(wanted, true, FADE_TICKS);
        }
        model.tick();
    }

    /** Begins an animation of its model, after which it goes on following. */
    public void play(@NotNull String animation) {
        if (model != null && !leaving && model.hasAnimation(animation)) model.getAnimationComponent().playAnimation(animation, false, FADE_TICKS);
    }

    /** It dies where it is and does not come back. */
    public void die() {
        if (model == null || leaving) return;
        leaving = true;
        model.removeWithDeathAnimation();
    }

    public void close() {
        if (model != null) model.removeModel();
        model = null;
    }
}
