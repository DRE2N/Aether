package de.erethon.aether.creature.mushroom;

import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

/** Everything a {@link BrownMushroom} does with its threads. */
final class BrownMushroomGoal extends MushroomGoal {

    private static final int PAUSE = 50;
    private static final int STAGGER_TICKS = 28;

    private static final double LASH_FROM = 1.8;
    private static final double LASH_HEIGHT = 1.8;
    private static final double LASH_DAMAGE = 0.8;
    /** So close it pulls people. */
    private static final double PULL_TO = 1.4;
    private static final double PULL = 0.32;
    private static final double STRONGEST_PULL = 0.7;

    private static final double ROOTS_FROM = 3.2;
    private static final double ROOTS_FARTHEST = 10;
    private static final double ROOTS_DAMAGE = 0.7;

    private @Nullable Vec3 place;
    private @Nullable Roots roots;

    BrownMushroomGoal(BrownMushroom mob) {
        super(mob, PAUSE, MushroomMove.LASH, MushroomMove.ROOTS);
    }

    @Override
    protected int staggerTicks() {
        return STAGGER_TICKS;
    }

    @Override
    protected boolean fits(MushroomMove candidate, LivingEntity target, double distance) {
        return switch (candidate) {
            case LASH -> distance > LASH_FROM && distance < MushroomMove.LASH_REACH && Math.abs(target.getY() - mob.getY()) < LASH_HEIGHT;
            case ROOTS -> distance > ROOTS_FROM && distance < ROOTS_FARTHEST && mob.ground(target.position()) != null && !Roots.isHeld(target);
            default -> false;
        };
    }

    @Override
    protected int warning(MushroomMove chosen, LivingEntity target) {
        return chosen.actsAt();
    }

    @Override
    protected @Nullable Telegraph begin(MushroomMove chosen, LivingEntity target) {
        if (chosen == MushroomMove.LASH) {
            mob.sound(Sound.ENTITY_HOGLIN_ANGRY, 0.8f, 0.7f);
            return Telegraph.lane(feet(), mob.facing(), MushroomMove.LASH_REACH * mob.size(), MushroomMove.LASH_WIDTH * mob.size())
                    .style(TelegraphStyle.QUAKE).by(mob.getBukkitLivingEntity()).charge(chosen.actsAt()).show();
        }
        place = mob.ground(target.position());
        if (place == null) place = target.position();
        mob.sound(Sound.BLOCK_ROOTED_DIRT_BREAK, 1.2f, 0.6f);
        return Telegraph.circle(mob.location(place), Roots.RADIUS).style(TelegraphStyle.QUAKE).by(mob.getBukkitLivingEntity()).charge(chosen.actsAt()).show();
    }

    @Override
    protected void act(MushroomMove current, int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        if (current == MushroomMove.LASH) lash(tick, target, area);
        else root(tick, target, area);
    }

    private void lash(int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        if (target != null && tick < MushroomMove.LASH_AIMS_UNTIL) {
            mob.turnTo(target);
            if (area != null) {
                area.face(mob.facing());
                // The middle of a lane is halfway along it.
                area.move(feet().add(mob.facing().multiply(MushroomMove.LASH_REACH * mob.size() / 2)));
            }
        }
        if (tick != MushroomMove.LASH.actsAt()) return;
        mob.sound(Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1, 0.6f);
        mob.sound(Sound.BLOCK_ROOTS_BREAK, 1.4f, 0.8f);
        Vector ahead = mob.facing();
        Location tip = feet().add(ahead.clone().multiply(MushroomMove.LASH_REACH * mob.size() * 0.75)).add(0, 0.7 * mob.size(), 0);
        tip.getWorld().spawnParticle(Particle.BLOCK, tip, 14, 0.3 + Math.abs(ahead.getX()) * 0.3, 0.1, 0.3 + Math.abs(ahead.getZ()) * 0.3, Material.MUSHROOM_STEM.createBlockData());
        for (LivingEntity victim : mob.enemies(mob.position(), MushroomMove.LASH_REACH * mob.size(), LASH_HEIGHT)) {
            double x = victim.getX() - mob.getX(), z = victim.getZ() - mob.getZ();
            double forward = x * ahead.getX() + z * ahead.getZ(), aside = z * ahead.getX() - x * ahead.getZ();
            if (!MushroomMove.lashes(forward, aside, victim.getBbWidth(), mob.size()) || !mob.getSensing().hasLineOfSight(victim)) continue;
            if (mob.hurt(victim, LASH_DAMAGE, mob.getTactics().damageType(), 0)) pull(victim);
        }
    }

    private void pull(LivingEntity victim) {
        Vec3 way = mob.position().subtract(victim.position()).multiply(1, 0, 1);
        double far = way.length() - PULL_TO * mob.size();
        if (far <= 0) return;
        Vec3 speed = way.normalize().scale(Math.min(STRONGEST_PULL, far * PULL));
        victim.getBukkitEntity().setVelocity(new Vector(speed.x, 0.18, speed.z));
    }

    private void root(int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        if (target != null && tick < MushroomMove.ROOTS_AIM_UNTIL) {
            mob.turnTo(target);
            Vec3 below = mob.ground(target.position());
            if (below != null) {
                place = below;
                if (area != null) area.move(mob.location(below));
            }
        }
        if (place == null) return;
        if (tick >= MushroomMove.ROOTS_AIM_UNTIL && tick < MushroomMove.ROOTS.actsAt() && tick % 2 == 0) {
            Location ground = mob.location(place).add(0, 0.1, 0);
            ground.getWorld().spawnParticle(Particle.BLOCK, ground, 6, 0.4, 0, 0.4, Material.ROOTED_DIRT.createBlockData());
        }
        if (tick != MushroomMove.ROOTS.actsAt()) return;
        roots = Roots.grow(mob, place, MushroomMove.ROOTS.interruptibleUntil() - MushroomMove.ROOTS.actsAt());
        for (LivingEntity victim : mob.enemies(place, Roots.RADIUS, 1.5)) {
            if (mob.hurt(victim, ROOTS_DAMAGE, mob.getTactics().damageType(), 0)) roots.hold(victim);
        }
    }

    private Location feet() {
        return mob.getBukkitEntity().getLocation();
    }

    /** Without its threads in the ground, the roots let go. */
    @Override
    protected void breakOff(MushroomMove current) {
        if (roots != null) roots.sink();
        roots = null;
    }

    @Override
    public void stop() {
        super.stop();
        roots = null;
        place = null;
    }
}
