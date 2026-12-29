package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.spellbook.api.EffectData;
import de.erethon.spellbook.api.SpellbookAPI;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.bukkit.Sound;

/** Does no damage, but slows somebody down for the others. */
final class ThrownNet extends Snowball {

    private static final int SLOW_TICKS = 60;
    private static final int SLOW_STACKS = 1;
    private static final float SPEED = 0.9f;

    private final AetherBaseMob thrower;

    private ThrownNet(AetherBaseMob thrower) {
        super(thrower.level(), thrower.getX(), thrower.getEyeY(), thrower.getZ(), new ItemStack(Items.COBWEB));
        this.thrower = thrower;
        setOwner(thrower);
    }

    static void throwAt(AetherBaseMob thrower, LivingEntity target) {
        ThrownNet net = new ThrownNet(thrower);
        double x = target.getX() - thrower.getX();
        double z = target.getZ() - thrower.getZ();
        double drop = Math.sqrt(x * x + z * z) * 0.16;
        net.shoot(x, target.getY(0.5) - net.getY() + drop, z, SPEED, 2);
        thrower.level().addFreshEntity(net);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity) && entity instanceof LivingEntity living && thrower.isValidCombatTarget(living);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (!(hit.getEntity() instanceof LivingEntity target)) return;
        EffectData slow = SpellbookAPI.getInstance().getLibrary().getEffectByID("Slow");
        if (slow != null && target.getBukkitEntity() instanceof org.bukkit.entity.LivingEntity victim) victim.addEffect(thrower.getBukkitLivingEntity(), slow, SLOW_TICKS, SLOW_STACKS);
        Cues.sound(thrower, Sound.BLOCK_COBWEB_PLACE, 1, 0.8f);
        if (thrower.getSquad() != null) thrower.getSquad().tactician().onSnared(target);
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
