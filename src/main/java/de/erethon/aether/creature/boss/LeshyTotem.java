package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import de.erethon.papyrus.CraftPDamageType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * A grown post that heals the Leshy while it is awake. It never dies: without health it falls asleep, nobody can hurt it
 * then, and he can wake it again.
 */
public class LeshyTotem extends FixedMob {

    /** What is left of a sleeping one. With none it would be dead. */
    private static final float ASLEEP_HEALTH = 1;
    private static final int FADE = 8;

    private boolean awake = true;
    private @Nullable LeshyBoss boss;

    protected LeshyTotem(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public LeshyTotem(NPCData data, World world) {
        this(data, world, null);
    }

    public LeshyTotem(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
    }

    /** From now on it belongs to his fight. */
    void serve(@NotNull LeshyBoss boss) {
        this.boss = boss;
    }

    public boolean isAwake() {
        return awake && !isRemoved() && !isDeadOrDying();
    }

    /** It has all of its health again. */
    public void wake() {
        if (awake || isRemoved()) return;
        awake = true;
        setHealth(getMaxHealth());
        if (!getModel().getAnimationComponent().playAnimation("rise", false, FADE)) getModel().getAnimationComponent().stopCurrentAnimations();
        play(Sound.ENTITY_CREAKING_ACTIVATE, 0.6f);
        shed(Particle.HAPPY_VILLAGER, null, 20);
    }

    public void sleep() {
        if (!awake || isRemoved()) return;
        awake = false;
        setHealth(ASLEEP_HEALTH);
        getModel().getAnimationComponent().playAnimation("asleep", true, FADE);
        play(Sound.ENTITY_CREAKING_DEACTIVATE, 0.6f);
        shed(Particle.BLOCK, Material.OAK_LOG, 30);
    }

    /** Like the Leshy himself it cannot be hurt from outside the fight. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        if (boss != null && source.getEntity() != null && source.getEntity().getBukkitEntity() instanceof Player player && !boss.takesPart(player)) return false;
        return awake && super.hurtServer(level, source, amount, type);
    }

    /** It never dies, so whoever hurts it gets the credit when the Leshy falls. */
    @Override
    public void addEventContributor(@NotNull UUID characterId) {
        super.addEventContributor(characterId);
        if (boss != null) boss.addEventContributor(characterId);
    }

    /** The last blow puts it to sleep instead of killing it. */
    @Override
    public void setHealth(float health) {
        if (health > 0 || !awake) super.setHealth(Math.max(health, awake ? 0 : ASLEEP_HEALTH));
        else sleep();
    }

    /** It breaks apart together with the fight. */
    void perish() {
        if (isRemoved()) return;
        if (!getModel().hasAnimation("death")) {
            remove(RemovalReason.DISCARDED);
            return;
        }
        getModel().removeWithDeathAnimation();
        remove(RemovalReason.KILLED);
    }

    private void shed(Particle particle, Material material, int count) {
        Location middle = getBukkitEntity().getLocation().add(0, 1.5, 0);
        middle.getWorld().spawnParticle(particle, middle, count, 0.4, 0.9, 0.4, 0, material == null ? null : material.createBlockData());
    }

    private void play(Sound sound, float pitch) {
        getBukkitEntity().getWorld().playSound(getBukkitEntity().getLocation(), sound, SoundCategory.HOSTILE, 2, pitch);
    }
}
