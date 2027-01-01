package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.ModelledMob;
import de.erethon.aether.creature.NPCData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/** Something small that a boss calls. It goes to whoever is closest and strikes, and dies together with its master. */
abstract class BossHelper extends ModelledMob {

    /**
     * How it strikes. The ticks are those of the animation, and the distances are in blocks.
     *
     * @param closest so close it goes
     * @param begins  so close it has to be
     * @param hits    so far it still hits
     */
    record Blow(@NotNull String animation, int ticks, int hitsAt, int rest, double closest, double begins, double hits, @NotNull Sound sound, float pitch) {
    }

    private static final int LOOK_AROUND = 20;

    private final Pursuit pursuit = new Pursuit();
    private final int riseTicks;
    private final @Nullable Blow blow;
    private @Nullable Player prey;
    private int age;
    private double damage;
    /** A large one strikes farther. A small one still has to get past the body of whoever it strikes. */
    private double reach = 1;
    /** Ticks since it began to strike. */
    private int struck = Integer.MAX_VALUE / 2;

    protected BossHelper(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        riseTicks = 0;
        blow = null;
    }

    protected BossHelper(NPCData data, World world, Integer overrideLevel, int riseTicks, @NotNull Blow blow) {
        super(data, world, overrideLevel);
        this.riseTicks = riseTicks;
        this.blow = blow;
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        clearAllAIGoals();
        play("rise", 0);
    }

    /** @param share of the full health of whoever its blow hits */
    final void strikesWith(double share) {
        damage = share;
    }

    @Override
    public void setSize(double factor) {
        super.setSize(factor);
        reach = Math.max(1, factor);
    }

    /** To be called every tick with everybody who fights its master. */
    final void hunt(@NotNull ActionBoss master, @NotNull List<Player> players) {
        if (++age <= riseTicks || blow == null || isDeadOrDying() || isRemoved()) return;
        if (prey == null || !players.contains(prey) || age % LOOK_AROUND == 0) {
            prey = players.stream().min(Comparator.comparingDouble(this::away)).orElse(null);
        }
        struck++;
        if (prey == null) {
            getNavigation().stop();
            return;
        }
        if (struck <= blow.ticks()) {
            if (struck == blow.hitsAt() && away(prey) <= blow.hits() * reach && master.nip(prey, getData().getID(), damage)) {
                getBukkitEntity().getWorld().playSound(getBukkitEntity().getLocation(), blow.sound(), SoundCategory.HOSTILE, 0.8f, blow.pitch());
            }
            return;
        }
        if (away(prey) > blow.closest() * reach) pursuit.follow(this, ((CraftPlayer) prey).getHandle(), 1);
        else getNavigation().stop();
        if (away(prey) > blow.begins() * reach || struck <= blow.ticks() + blow.rest()) return;
        struck = 0;
        getNavigation().stop();
        getLookControl().setLookAt(((CraftPlayer) prey).getHandle());
        play(blow.animation(), 2);
    }

    /** It falls apart together with its master. */
    final void perish() {
        if (isRemoved() || isDeadOrDying()) return;
        getModel().removeWithDeathAnimation();
        remove(RemovalReason.KILLED);
    }

    private double away(Player player) {
        return player.getLocation().distance(getBukkitEntity().getLocation());
    }

    /** Whoever leads it decides how it moves. */
    @Override
    protected boolean canRun() {
        return false;
    }
}
