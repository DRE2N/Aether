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

/** A dead knight that Algatus has raised. It walks to whoever is closest and strikes, and falls apart with its master. */
public class CryptKnight extends ModelledMob {

    private static final int RISE_TICKS = 34;
    private static final int SLASH_TICKS = 26;
    /** Frame of the animation at which it hits. */
    private static final int HITS_AT = 12;
    private static final int REST = 24;
    private static final int LOOK_AROUND = 20;
    private static final double REACH = 2.6;
    private static final double DAMAGE = 0.06;

    private final Pursuit pursuit = new Pursuit();
    private @Nullable Player prey;
    private int age;
    /** Ticks since it began to strike. */
    private int slash = SLASH_TICKS + REST;

    protected CryptKnight(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public CryptKnight(NPCData data, World world) {
        this(data, world, null);
    }

    public CryptKnight(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        clearAllAIGoals();
        getModel().getAnimationComponent().playAnimation("rise", false, 0);
    }

    /** To be called every tick with everybody who fights its master. */
    void hunt(@NotNull ActionBoss master, @NotNull List<Player> players) {
        if (++age <= RISE_TICKS || isDeadOrDying() || isRemoved()) return;
        if (prey == null || !players.contains(prey) || age % LOOK_AROUND == 0) {
            prey = players.stream().min(Comparator.comparingDouble(this::away)).orElse(null);
        }
        slash++;
        if (prey == null) {
            getNavigation().stop();
            return;
        }
        if (slash <= SLASH_TICKS) {
            if (slash == HITS_AT && away(prey) <= REACH && master.nip(prey, DAMAGE)) play(Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.7f);
            return;
        }
        if (away(prey) > REACH - 0.6) pursuit.follow(this, ((CraftPlayer) prey).getHandle(), 1);
        else getNavigation().stop();
        if (away(prey) > REACH - 0.4 || slash <= SLASH_TICKS + REST) return;
        slash = 0;
        getNavigation().stop();
        getLookControl().setLookAt(((CraftPlayer) prey).getHandle());
        getModel().getAnimationComponent().playAnimation("slash", false, 2);
    }

    /** It falls apart together with its master. */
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
