package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.CryptSettings;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.papyrus.combat.CombatMath;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import de.erethon.spellbook.spells.vfx.SkillLook;
import de.erethon.spellbook.spells.vfx.SkillModel;
import de.erethon.spellbook.utils.ItemProjectile;
import net.kyori.adventure.key.Key;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Trident;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The dome around {@link ZamuelBoss} that throws projectiles back. A projectile that is about to fly into it really hits
 * him, so that the skill behind it does its damage. He takes none of it, it only is measured and flies back to whoever
 * shot.
 */
final class ReflectingDome {

    static final double RADIUS = 5;
    /** Faster than any projectile gets to the dome from there in one tick. */
    private static final double AROUND = RADIUS + 5;
    /** A projectile without a shooter belongs to whoever stood this close to where it began. */
    private static final double THROWER = 2.5;
    /** Share of their health that somebody gets back if nobody knows what the projectile does. */
    private static final double UNKNOWN = 0.1;
    private static final double BOLT_SPEED = 1.1;
    private static final double BOLT_RADIUS = 0.8;
    private static final int BOLT_TICKS = 40;
    private static final Key CHIME = Key.key("block.amethyst_block.chime");

    private final ZamuelBoss boss;
    private final CryptSettings settings;
    private final Bolts bolts;
    private final Set<UUID> thrown = new HashSet<>();
    private @Nullable Telegraph mark;
    private int left;
    private boolean reflecting;
    private double measured;
    private @Nullable DamageSource cause;

    ReflectingDome(@NotNull ZamuelBoss boss, @NotNull CryptSettings settings) {
        this.boss = boss;
        this.settings = settings;
        bolts = new Bolts(boss.getBukkitLivingEntity());
    }

    void open() {
        if (mark != null) mark.close();
        left = settings.domeTicks();
        mark = Telegraph.circle(boss.getBukkitEntity().getLocation(), RADIUS).by(boss.getBukkitLivingEntity())
                .volume(TelegraphVolume.DOME).aura().style(TelegraphStyle.STEEL).follow(boss.getBukkitLivingEntity()).lasting(left).show();
    }

    boolean isUp() {
        return left > 0;
    }

    /** How much of its time is left, from 0 to 1. */
    double share() {
        return (double) left / settings.domeTicks();
    }

    /** Whether a projectile is hitting him right now, only to be measured. */
    boolean isReflecting() {
        return reflecting;
    }

    /** Takes note of damage that he does not take, as much as his resistance would have left of it. */
    void measure(@NotNull DamageSource source, float amount, @NotNull CraftPDamageType type) {
        double penetration = source.getEntity() instanceof LivingEntity attacker ? attacker.getAttributeValue(type.penetration) : 0;
        measured += CombatMath.applyResistance(amount, boss.getAttributeValue(type.resistance), penetration);
        if (source.getEntity() != null) cause = source;
    }

    /** To be called every tick with everybody who takes part. */
    void tick(@NotNull List<Player> players) {
        if (left > 0) {
            catchProjectiles(players);
            if (--left == 0 && mark != null) mark.close();
        }
        bolts.tick(players);
    }

    void close() {
        if (mark != null) mark.close();
        left = 0;
        bolts.clear();
        thrown.clear();
    }

    private void catchProjectiles(List<Player> players) {
        Location middle = boss.getBukkitEntity().getLocation();
        Vector center = middle.toVector();
        for (var near : middle.getWorld().getNearbyEntities(middle, AROUND, AROUND, AROUND, entity -> entity instanceof Projectile)) {
            Projectile projectile = (Projectile) near;
            if (projectile instanceof FishHook || projectile instanceof EnderPearl || thrown.contains(projectile.getUniqueId())) continue;
            if (projectile instanceof AbstractArrow arrow && arrow.isInBlock()) continue;
            Vector from = projectile.getLocation().toVector();
            Vector step = projectile.getVelocity();
            double contact = contact(center, RADIUS, from, step);
            if (contact < 0 || step.lengthSquared() < 0.01) continue;
            // What began inside was shot by somebody inside, or comes from him.
            Location origin = projectile.getOrigin();
            if (origin != null && origin.toVector().distanceSquared(center) < RADIUS * RADIUS) continue;
            Player shooter = shooter(projectile, origin, players);
            if (shooter == null || shooter.getLocation().toVector().distanceSquared(center) < RADIUS * RADIUS) continue;
            if (!QxlInstanceScope.canInteract(boss, (org.bukkit.entity.Entity) shooter)) continue;
            thrown.add(projectile.getUniqueId());
            throwBack(projectile, shooter, from.add(step.multiply(contact)).toLocation(middle.getWorld()));
        }
    }

    private static @Nullable Player shooter(Projectile projectile, @Nullable Location origin, List<Player> players) {
        if (projectile.getShooter() != null) return projectile.getShooter() instanceof Player player ? player : null;
        // Some skills throw weapons that do not know who threw them.
        if (origin == null || !(((CraftEntity) projectile).getHandle() instanceof ItemProjectile)) return null;
        return players.stream().filter(player -> player.getEyeLocation().distanceSquared(origin) <= THROWER * THROWER)
                .min(Comparator.comparingDouble(player -> player.getEyeLocation().distanceSquared(origin))).orElse(null);
    }

    private void throwBack(Projectile projectile, Player shooter, Location point) {
        double listed = projectile instanceof AbstractArrow arrow ? arrow.getDamage() : 0;
        // Arrows are no CraftProjectile.
        var handle = (net.minecraft.world.entity.projectile.Projectile) ((CraftEntity) projectile).getHandle();
        measured = 0;
        cause = null;
        reflecting = true;
        try {
            handle.preHitTargetOrDeflectSelf(new EntityHitResult(boss, new Vec3(point.getX(), point.getY(), point.getZ())));
        } finally {
            reflecting = false;
        }
        // A trident that can be picked up is the weapon of somebody, so it only drops.
        if (projectile instanceof Trident trident && trident.getPickupStatus() == AbstractArrow.PickupStatus.ALLOWED) {
            trident.setVelocity(new Vector());
        } else if (handle instanceof ItemProjectile item) {
            // Removing it any other way would leave the weapon floating there.
            item.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        } else projectile.remove();
        PlainParticles.show(boss.getBukkitLivingEntity(), point, viewer -> viewer.spawnParticle(Particle.ELECTRIC_SPARK, point, 20, 0.2, 0.2, 0.2, 0.3));
        SkillModel.scatter(SkillLook.painted(boss.getBukkitLivingEntity()), point, null, "swordstorm", "shard", 5, 1.2, 1, 0.5f, 7);
        point.getWorld().playSound(net.kyori.adventure.sound.Sound.sound(CHIME, net.kyori.adventure.sound.Sound.Source.HOSTILE, 1.6f, 1.6f), point.getX(), point.getY(), point.getZ());

        double damage = measured > 0 ? measured : listed;
        Vector way = shooter.getLocation().add(0, 0.9, 0).toVector().subtract(point.toVector());
        if (way.lengthSquared() < 0.01) return;
        bolts.fly(Bolts.Kind.STEEL, point, way, BOLT_SPEED, BOLT_RADIUS, BOLT_TICKS, hit -> {
            var health = hit.getAttribute(Attribute.MAX_HEALTH);
            if (health != null) boss.enchantBy(hit, "dome", reflected(damage, health.getValue(), settings.reflectMost()));
        });
    }

    /**
     * @param damage what the projectile would have done to him, or 0 if nobody knows
     * @return what it does to the player it comes back to
     */
    static double reflected(double damage, double health, double most) {
        return Math.min(damage > 0 ? damage : health * UNKNOWN, health * most);
    }

    /**
     * Where something that moves by a step first is in a ball. It looks at the whole step, as fast things would skip the
     * edge.
     *
     * @return the share of the step, 0 if it already is inside, or -1 if it does not get there
     */
    static double contact(@NotNull Vector center, double radius, @NotNull Vector from, @NotNull Vector step) {
        Vector off = from.clone().subtract(center);
        double outside = off.lengthSquared() - radius * radius;
        if (outside <= 0) return 0;
        double length = step.lengthSquared();
        double towards = off.dot(step);
        double root = towards * towards - length * outside;
        if (length == 0 || towards >= 0 || root < 0) return -1;
        double share = (-towards - Math.sqrt(root)) / length;
        return share <= 1 ? share : -1;
    }
}
