package de.erethon.aether.creature;

import de.erethon.papyrus.CraftPDamageType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import org.bukkit.event.entity.EntityRemoveEvent;

/**
 * Hurts as much as a blow of its shooter, a little less because it comes from afar. An arrow of vanilla knows nothing
 * of the attack of a mob: it takes its damage from its speed and ignores resistance.
 */
public final class MobArrow extends Arrow {

    /** What an arrow deals of the attack of its shooter, before resistance. */
    static final double DAMAGE_SHARE = 0.8;

    private final AetherBaseMob shooter;

    MobArrow(AetherBaseMob shooter, ItemStack ammunition, ItemStack weapon) {
        super(shooter.level(), shooter, ammunition.copyWithCount(1), weapon.isEmpty() ? null : weapon);
        this.shooter = shooter;
        if (weapon.is(Items.CROSSBOW)) setSoundEvent(SoundEvents.CROSSBOW_HIT);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity) && entity instanceof LivingEntity living && shooter.isValidCombatTarget(living);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (!(hit.getEntity() instanceof LivingEntity target) || !(level() instanceof ServerLevel level)) return;
        CraftPDamageType type = shooter.getTactics().damageType();
        double damage = shooter.getAttributeValue(type.advantage) * DAMAGE_SHARE;
        damage = shooter.getBukkitEntity().onAttack(target.getBukkitEntity(), damage, type.apiType);
        shooter.setLastHurtMob(target);
        if (target.hurtServer(level, damageSources().arrow(this, shooter), (float) damage, type)) {
            target.setArrowCount(target.getArrowCount() + 1);
            doPostHurtEffects(target);
        }
        playSound(getHitGroundSoundEvent(), 1, 1.2f / (random.nextFloat() * 0.2f + 0.9f));
        discard(EntityRemoveEvent.Cause.HIT);
    }

    /** Without its shooter it would be an arrow of vanilla again. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
