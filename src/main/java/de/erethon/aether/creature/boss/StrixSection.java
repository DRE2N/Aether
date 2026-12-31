package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.spells.vfx.ModelProp;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.minecraft.world.entity.Entity;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * A part of the fight against Strix, such as a trial or a fight against her porcelain. Only one runs at a time. Whatever a
 * section makes with the methods below is gone when it ends, no matter how: over, reset, wiped or because she is gone.
 */
abstract class StrixSection {

    private record Later(int at, Runnable what) {
    }

    protected final StrixBoss her;
    /** Areas that warn and then strike. They are ticked and cleared by the section. */
    protected final Blasts blasts = new Blasts();
    private final List<Later> plans = new ArrayList<>();
    private final List<ModelProp> props = new ArrayList<>();
    private final List<Telegraph> marks = new ArrayList<>();
    private final List<AetherBaseMob> mobs = new ArrayList<>();
    private final Map<UUID, DodgeCue> cues = new HashMap<>();
    private final StrixBlocks blocks = new StrixBlocks();
    private int age;
    private boolean closed;

    StrixSection(@NotNull StrixBoss her) {
        this.her = her;
    }

    /** @return whether it is over */
    protected abstract boolean tick();

    /** For what the methods below cannot take away by themselves. Can be called at any time, but only once. */
    protected void onClose() {
    }

    /** @return whether it is over */
    final boolean run() {
        age++;
        for (Later plan : List.copyOf(plans)) if (!closed && plan.at <= age && plans.remove(plan)) plan.what.run();
        if (closed) return false;
        blasts.tick(players());
        for (ModelProp prop : List.copyOf(props)) if (!prop.tick()) props.remove(prop);
        marks.removeIf(Telegraph::isOver);
        cues.values().removeIf(cue -> {
            boolean over = cue.tick();
            if (over) cue.close();
            return over;
        });
        return !closed && tick();
    }

    final void close() {
        if (closed) return;
        closed = true;
        onClose();
        quiet();
        props.forEach(ModelProp::remove);
        props.clear();
        List.copyOf(mobs).forEach(this::remove);
        blocks.restore();
    }

    /** Takes away everything that warns and everything that is planned. What stands in the hall stays. */
    final void quiet() {
        plans.clear();
        blasts.clear();
        marks.forEach(Telegraph::close);
        marks.clear();
        cues.values().forEach(DodgeCue::close);
        cues.clear();
    }

    // -- What a section can use

    /** Ticks since it has begun. */
    protected final int age() {
        return age;
    }

    /** Everybody who can fight right now. */
    protected final @NotNull List<Player> players() {
        return her.players();
    }

    /** The middle of the floor of this hall, at the height of the feet of players. */
    protected final @NotNull Location middle() {
        return her.middle();
    }

    /** Does something after that many ticks, unless the section is over by then. */
    protected final void later(int ticks, @NotNull Runnable what) {
        plans.add(new Later(age + ticks, what));
    }

    /** Shows a mark that lasts until it is closed, its time is over or the section ends. */
    protected final @NotNull Telegraph mark(@NotNull Telegraph telegraph) {
        marks.add(telegraph);
        return telegraph.show();
    }

    /** A blue circle. Blue means for all players that they should go there. */
    protected final @NotNull Telegraph here(@NotNull Location place, double radius) {
        return mark(Telegraph.circle(place, radius).by(her.getBukkitLivingEntity()).aura().style(TelegraphStyle.BULWARK));
    }

    /** A model without a creature, which looks where the place looks. Null if there is no such model. */
    protected final @Nullable ModelProp prop(@NotNull String model, @NotNull Location place, double size) {
        ModelProp prop = ModelProp.show(model, place, size);
        if (prop != null) props.add(prop);
        return prop;
    }

    /**
     * A creature that belongs to this section and fights everybody, see {@link StrixBoss#enlist} for one that should not.
     *
     * @param health what it can take, as a share of her health
     * @return null if there is no such creature
     */
    protected final <T extends AetherBaseMob> @Nullable T mob(@NotNull String creature, @NotNull Class<T> type, @NotNull Location place, double health) {
        T mob = her.place(creature, type, place, health);
        if (mob != null) mobs.add(mob);
        return mob;
    }

    protected final void remove(@NotNull AetherBaseMob mob) {
        mobs.remove(mob);
        her.dismiss(mob);
        // Whatever is dying has to finish that.
        if (!mob.isRemoved() && !mob.isDeadOrDying()) mob.remove(Entity.RemovalReason.DISCARDED);
    }

    /** From now on somebody else takes care of it. */
    protected final void release(@NotNull AetherBaseMob mob) {
        mobs.remove(mob);
    }

    /** Blocks that are put back as they were. */
    protected final @NotNull StrixBlocks blocks() {
        return blocks;
    }

    /** Tells a player with a closing ring and three beats when to roll through a blow that comes in that many ticks. */
    protected final void cue(@NotNull Player player, int ticks) {
        if (ticks > 0 && ticks <= DodgeCue.TICKS) cues.computeIfAbsent(player.getUniqueId(), id -> new DodgeCue(her.getBukkitLivingEntity(), player, ticks));
    }

    /** A sound that everybody in the hall hears equally well. */
    protected final void play(@NotNull Key sound, float volume, float pitch) {
        her.play(sound, volume, pitch);
    }

    protected final void play(@NotNull Location place, @NotNull Key sound, float volume, float pitch) {
        place.getWorld().playSound(Sound.sound(sound, Sound.Source.HOSTILE, volume, pitch), place.getX(), place.getY() + 1, place.getZ());
    }

    protected static @NotNull ThreadLocalRandom random() {
        return ThreadLocalRandom.current();
    }

    /** How far a player stands from a place, without the height. */
    protected static double away(@NotNull Player player, @NotNull Location place) {
        return Math.hypot(player.getX() - place.getX(), player.getZ() - place.getZ());
    }
}
