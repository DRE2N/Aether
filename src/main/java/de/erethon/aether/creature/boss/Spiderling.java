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

/** A small spider out of an egg of the Broodmother. It runs to whoever is closest and bites, and dies with its mother. */
public class Spiderling extends ModelledMob {

    private static final int RISE_TICKS = 12;
    private static final int BITE_TICKS = 14;
    /** Frame of the animation at which it bites. */
    private static final int BITES_AT = 8;
    private static final int REST = 28;
    private static final int LOOK_AROUND = 20;
    private static final double REACH = 2.1;
    private static final double DAMAGE = 0.05;
    private static final double HOP = 0.28;

    private final Pursuit pursuit = new Pursuit();
    private @Nullable Player prey;
    private int age;
    /** Ticks since it began to bite. */
    private int bite = BITE_TICKS + REST;

    protected Spiderling(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public Spiderling(NPCData data, World world) {
        this(data, world, null);
    }

    public Spiderling(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        clearAllAIGoals();
        getModel().getAnimationComponent().playAnimation("rise", false, 0);
        double way = random.nextDouble() * 2 * Math.PI;
        setDeltaMovement(Math.cos(way) * HOP, HOP, Math.sin(way) * HOP);
    }

    /** To be called every tick with everybody who fights its mother. */
    void hunt(@NotNull ActionBoss mother, @NotNull List<Player> players) {
        if (++age <= RISE_TICKS || isDeadOrDying() || isRemoved()) return;
        if (prey == null || !players.contains(prey) || age % LOOK_AROUND == 0) {
            prey = players.stream().min(Comparator.comparingDouble(this::away)).orElse(null);
        }
        bite++;
        if (prey == null) {
            getNavigation().stop();
            return;
        }
        if (bite <= BITE_TICKS) {
            if (bite == BITES_AT && away(prey) <= REACH + 0.4 && mother.nip(prey, DAMAGE)) play(Sound.ENTITY_SPIDER_HURT, 1.9f);
            return;
        }
        if (away(prey) > REACH - 0.6) pursuit.follow(this, ((CraftPlayer) prey).getHandle(), 1);
        else getNavigation().stop();
        if (away(prey) > REACH || bite <= BITE_TICKS + REST) return;
        bite = 0;
        getNavigation().stop();
        getLookControl().setLookAt(((CraftPlayer) prey).getHandle());
        getModel().getAnimationComponent().playAnimation("bite", false, 2);
    }

    /** It falls over together with its mother. */
    void perish() {
        if (isRemoved() || isDeadOrDying()) return;
        getModel().removeWithDeathAnimation();
        remove(RemovalReason.KILLED);
    }

    private double away(Player player) {
        return player.getLocation().distance(getBukkitEntity().getLocation());
    }

    private void play(Sound sound, float pitch) {
        getBukkitEntity().getWorld().playSound(getBukkitEntity().getLocation(), sound, SoundCategory.HOSTILE, 0.8f, pitch);
    }
}
