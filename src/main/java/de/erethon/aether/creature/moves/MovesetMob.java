package de.erethon.aether.creature.moves;

import de.erethon.aether.creature.ModelledMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.papyrus.CraftPDamageType;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftSound;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A mob with a model that does more than to strike. What that is comes from its {@link MoveGoal}. */
public abstract class MovesetMob extends ModelledMob {

    private static final float TURNING = 14;
    /** How far below somebody in the air the ground may be. */
    private static final double DEEPEST = 3;

    private @Nullable MoveGoal<?, ?> moves;

    protected MovesetMob(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    protected MovesetMob(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
    }

    protected void fightWith(MoveGoal<?, ?> moves) {
        this.moves = moves;
        goalSelector.addGoal(-1, moves);
    }

    /** How large its model is, which all distances grow with. */
    public double size() {
        return getModel().getScaleModifier();
    }

    /** They have their own ways to fight as a group. */
    @Override
    public boolean hasOwnTechniques() {
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        float before = getHealth();
        boolean hurt = super.hurtServer(level, source, amount, type);
        if (hurt && isAlive() && moves != null) moves.onHurt(before - getHealth());
        return hurt;
    }

    @Override
    public void die(DamageSource damageSource) {
        if (moves != null) moves.abort();
        super.die(damageSource);
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        if (moves != null) moves.abort();
        super.onRemoval(reason);
    }

    @Override
    public @Nullable SoundEvent getAmbientSound() {
        return sound(data.getAmbientSound(), super.getAmbientSound());
    }

    @Override
    public @Nullable SoundEvent getHurtSound(DamageSource source) {
        return sound(data.getHurtSound(), super.getHurtSound(source));
    }

    @Override
    public @Nullable SoundEvent getDeathSound() {
        return sound(data.getDeathSound(), super.getDeathSound());
    }

    private static @Nullable SoundEvent sound(@Nullable Sound chosen, @Nullable SoundEvent usual) {
        return chosen == null ? usual : CraftSound.bukkitToMinecraft(chosen);
    }

    // What its moves need

    public void play(String animation, int fade) {
        getModel().getAnimationComponent().playAnimation(animation, false, fade);
    }

    public void sound(Sound sound, float volume, float pitch) {
        getBukkitEntity().getWorld().playSound(getBukkitEntity(), sound, SoundCategory.HOSTILE, volume, pitch);
    }

    public Vector facing() {
        double yaw = Math.toRadians(getYRot());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    public void turnTo(LivingEntity target) {
        float wanted = (float) Math.toDegrees(Math.atan2(getX() - target.getX(), target.getZ() - getZ()));
        float yaw = Mth.approachDegrees(getYRot(), wanted, TURNING);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    public Location location(Vec3 place) {
        return new Location(getBukkitEntity().getWorld(), place.x, place.y, place.z);
    }

    public double distanceOnGround(LivingEntity target) {
        return Math.hypot(target.getX() - getX(), target.getZ() - getZ());
    }

    /** Everybody it may hurt whose body touches a circle on the ground. */
    public List<LivingEntity> enemies(Vec3 middle, double radius, double height) {
        return level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(middle, 0, 0, 0).inflate(radius + 1, height, radius + 1),
                other -> isValidCombatTarget(other) && other.position().subtract(middle).horizontalDistance() <= radius + other.getBbWidth() / 2);
    }

    /** @param share of its strength */
    public boolean hurt(LivingEntity victim, double share, CraftPDamageType type, double knockback) {
        var source = damageSources().mobAttack(this);
        float damage = (float) (getAttributeValue(type.advantage) * share);
        if (!victim.hurtServer((ServerLevel) level(), source, damage, type)) return false;
        if (knockback > 0) victim.knockback(knockback, getX() - victim.getX(), getZ() - victim.getZ(), source, damage, this, EntityKnockbackEvent.Cause.ENTITY_ATTACK);
        return true;
    }

    /** @return the ground at or below that place, or null if there is none */
    public @Nullable Vec3 ground(Vec3 place) {
        Vec3 from = place.add(0, 0.5, 0);
        if (!level().hasChunkAt(BlockPos.containing(from))) return null;
        var hit = level().clip(new ClipContext(from, from.subtract(0, DEEPEST + 0.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
    }
}
