package de.erethon.aether.creature.boss;

import com.magmaguy.freeminecraftmodels.customentity.ModeledEntity;
import com.magmaguy.freeminecraftmodels.dataconverter.FileModelConverter;
import de.erethon.aether.Aether;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Something that stands in a hall of Strix and moves, but that nobody can touch, such as a lectern or the great scales. */
final class StrixProp {

    private static final int FADE_TICKS = 2;

    private final ModeledEntity model;
    private String pose = "idle";
    private int poseIn;

    private StrixProp(ModeledEntity model) {
        this.model = model;
    }

    /** @return null if there is no such model */
    static @Nullable StrixProp show(@NotNull String id, @NotNull Location place, double size) {
        if (!FileModelConverter.getConvertedFileModels().containsKey(id)) {
            Aether.log("There is no model " + id + ", so it is missing from the fight against Strix.");
            return null;
        }
        ModeledEntity model = new ModeledEntity(id, place.clone());
        model.setTickedByOwner(true);
        model.setIntangible(true);
        model.setScaleModifier(size);
        model.spawn(place.clone());
        model.getSkeleton().getSkeletonWatchers().refresh();
        return new StrixProp(model);
    }

    /** It stays like this from now on, for example "open" or "left". */
    void pose(@NotNull String animation) {
        pose = animation;
        poseIn = 0;
        if (model.hasAnimation(animation)) model.getAnimationComponent().playAnimation(animation, true, FADE_TICKS);
    }

    /**
     * Moves once.
     *
     * @param ticks length of the animation
     * @param then  the pose in which it stays afterwards
     */
    void play(@NotNull String animation, int ticks, @NotNull String then) {
        pose = then;
        poseIn = ticks;
        if (model.hasAnimation(animation)) model.getAnimationComponent().playAnimation(animation, false, FADE_TICKS);
    }

    void resize(double size) {
        model.setScaleModifier(size);
    }

    /** Takes a part of it away, together with everything that hangs on it. */
    void hide(@NotNull String bone) {
        model.hideBones(bone::equals);
    }

    void show(@NotNull String bone) {
        model.showBones(bone::equals);
    }

    /** Leaves nothing of it but this part. */
    void showOnly(@NotNull String bone) {
        model.showOnly(bone::equals);
    }

    void move(@NotNull Location place) {
        model.setSpawnLocation(place.clone());
    }

    @NotNull Location place() {
        return model.getSpawnLocation();
    }

    /** @return whether it is still there */
    boolean tick() {
        if (model.isRemoved()) return false;
        model.tick();
        if (poseIn > 0 && --poseIn == 0) pose(pose);
        return true;
    }

    void remove() {
        model.removeModel();
    }
}
