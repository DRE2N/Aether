package de.erethon.aether.creature.boss;

import com.magmaguy.freeminecraftmodels.customentity.ModeledEntity;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/** A body that hangs upside down below the feet of a boss, as if the ground were water. Nobody can touch it. */
public final class Reflection {

    private static final int FADE_TICKS = 5;
    private static final double MOVING = 0.0004;
    /** Blocks per tick, faster than anybody runs. */
    private static final double SWIMMING = 0.6;
    private static final double ARRIVED = 1;
    private static final double SINKING = 0.06;
    /** After that many ticks it attacks wherever it is. */
    static final int LONGEST_HUNT = 40;

    private @Nullable ModeledEntity model;
    private @Nullable Location last;
    private boolean leaving;
    /** Where it dies, a little deeper every tick. */
    private @Nullable Location grave;
    private @Nullable Errand errand;
    /** On its way back to the feet of the boss. */
    private boolean returning;

    /** It swims below somebody, attacks from there, and somebody else decides what comes of it. */
    private static final class Errand {

        private final Player prey;
        private final BossMove move;
        private final Consumer<Location> struck;
        private int ticks;
        /** Ticks since its attack has begun, or -1. */
        private int attack = -1;

        private Errand(Player prey, BossMove move, Consumer<Location> struck) {
            this.prey = prey;
            this.move = move;
            this.struck = struck;
        }
    }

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
        errand = null;
        returning = false;
    }

    /**
     * @param above where the boss stands
     * @param floor height of the ground
     */
    void tick(@NotNull Location above, double floor) {
        Location place = above.clone();
        place.setY(2 * floor - above.getY());
        if (errand != null && last != null && model != null && !leaving) place = follow(errand, floor);
        else if (returning && last != null) {
            place = swim(place);
            returning = place.getX() != above.getX() || place.getZ() != above.getZ();
        }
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
        } else if (grave != null) {
            model.setSpawnLocation(grave.subtract(0, SINKING, 0));
        }
        model.tick();
    }

    /**
     * It leaves the boss, attacks below somebody and comes back.
     *
     * @param struck gets the place and direction of the attack when it hits
     */
    void hunt(@NotNull Player prey, @NotNull BossMove move, @NotNull Consumer<Location> struck) {
        errand = new Errand(prey, move, struck);
    }

    /** It comes back at once. */
    void recall() {
        errand = null;
        returning = true;
    }

    /** Where it is, or null if there is none. */
    @Nullable Location place() {
        return model == null || leaving || last == null ? null : last.clone();
    }

    private Location follow(Errand errand, double floor) {
        if (errand.attack >= 0) {
            if (++errand.attack == errand.move.strikes().getFirst().tick()) errand.struck.accept(last.clone());
            if (errand.attack >= errand.move.ticks()) recall();
            return last.clone();
        }
        boolean lost = !errand.prey.isValid() || errand.prey.getWorld() != last.getWorld();
        Location goal = lost ? last.clone() : errand.prey.getLocation();
        goal.setY(floor);
        // It keeps its own direction, not that of the player.
        goal.setRotation(last.getYaw(), 0);
        Location place = swim(goal);
        if (lost || ++errand.ticks >= LONGEST_HUNT || place.distanceSquared(goal) < ARRIVED * ARRIVED) {
            errand.attack = 0;
            play(errand.move.animation());
        }
        return place;
    }

    /** One step towards a place, looking where it goes. */
    private Location swim(Location goal) {
        Vector way = goal.toVector().subtract(last.toVector()).setY(0);
        if (way.length() <= SWIMMING) return goal;
        Location place = last.clone().add(way.normalize().multiply(SWIMMING));
        place.setY(goal.getY());
        place.setDirection(way);
        return place;
    }

    /** Begins an animation of its model, after which it goes on following. */
    public void play(@NotNull String animation) {
        if (model != null && !leaving && model.hasAnimation(animation)) model.getAnimationComponent().playAnimation(animation, false, FADE_TICKS);
    }

    /**
     * It dies where it is and does not come back.
     *
     * @param begun ticks of its death that have already been seen
     */
    public void die(int begun) {
        if (model == null || leaving) return;
        leaving = true;
        grave = last == null ? null : last.clone();
        model.removeWithDeathAnimation();
        for (int i = 0; i < begun; i++) model.getAnimationComponent().tick();
    }

    public void close() {
        if (model != null) model.removeModel();
        model = null;
    }
}
