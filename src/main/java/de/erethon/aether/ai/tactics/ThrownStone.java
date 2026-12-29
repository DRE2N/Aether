package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.papyrus.CraftPDamageType;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** Hurts little, but pushes people off the place they feel safe on. */
final class ThrownStone extends Snowball {

    private static final double DAMAGE_SHARE = 0.35;
    private static final double KNOCKBACK = 0.6;
    private static final float SPEED = 1.3f;
    private static final float INACCURACY = 3;

    private final AetherBaseMob thrower;

    private ThrownStone(AetherBaseMob thrower) {
        super(thrower.level(), thrower.getX(), thrower.getEyeY(), thrower.getZ(), new ItemStack(Items.COBBLESTONE));
        this.thrower = thrower;
        setOwner(thrower);
    }

    static void throwAt(AetherBaseMob thrower, LivingEntity target) {
        ThrownStone stone = new ThrownStone(thrower);
        double x = target.getX() - thrower.getX();
        double z = target.getZ() - thrower.getZ();
        double drop = Math.sqrt(x * x + z * z) * 0.1;
        stone.shoot(x, target.getY(0.6) - stone.getY() + drop, z, SPEED, INACCURACY);
        thrower.level().addFreshEntity(stone);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity) && entity instanceof LivingEntity living && thrower.isValidCombatTarget(living);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (!(hit.getEntity() instanceof LivingEntity target) || !(level() instanceof ServerLevel level)) return;
        var source = damageSources().mobProjectile(this, thrower);
        CraftPDamageType type = thrower.getTactics().damageType();
        float damage = (float) (thrower.getAttributeValue(type.advantage) * DAMAGE_SHARE);
        if (target.hurtServer(level, source, damage, type)) {
            target.knockback(KNOCKBACK, thrower.getX() - target.getX(), thrower.getZ() - target.getZ(), source, damage,
                    thrower, EntityKnockbackEvent.Cause.ENTITY_ATTACK);
        }
    }

    /** Without the particles of a snowball. */
    @Override
    protected void onHit(HitResult hit) {
        if (hit instanceof EntityHitResult entity) onHitEntity(entity);
        discard();
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
