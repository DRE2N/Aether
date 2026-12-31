package de.erethon.aether.creature.hellhound;

import de.erethon.aether.ai.tactics.Squad;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.moves.MoveGoal;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.api.EffectData;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Everything a {@link Hellhound} does besides biting. The area is shown before, and the animations are made for exactly these ticks. */
final class HellhoundGoal extends MoveGoal<Hellhound, HellhoundMove> {

    /** Between two moves it bites. */
    private static final int PAUSE = 50;

    private static final double POUNCE_FARTHEST = 9;
    private static final double POUNCE_RADIUS = 1.3;
    private static final double POUNCE_DAMAGE = 1.2;
    private static final double POUNCE_HEIGHT = 2;
    private static final double GRAVITY = 0.08;

    private static final double FIRE_REACH = 5.5;
    private static final double FIRE_HEIGHT = 2.5;
    private static final double FIRE_DAMAGE = 1.2;
    private static final String BURNING = "Burning";
    /** It burns once a second, for as much as a bite. */
    private static final int BURNING_TICKS = 30;

    private static final double HOWL_RANGE = 16;
    private static final int FURY_TICKS = 140;
    /** So many have to fight before one of them howls. */
    private static final int PACK = 2;
    /** Length of the animation. */
    private static final int STAGGER_TICKS = 18;

    private final Set<UUID> burnt = new HashSet<>();
    private Vec3 leap = Vec3.ZERO;
    private Vec3 impact = Vec3.ZERO;

    HellhoundGoal(Hellhound mob, HellhoundKind kind) {
        super(mob, PAUSE, kind.moves());
    }

    @Override
    protected int staggerTicks() {
        return STAGGER_TICKS;
    }

    @Override
    protected void soundStagger() {
        mob.sound(Sound.ENTITY_WOLF_BIG_WHINE, 1.2f, 0.7f);
    }

    @Override
    protected boolean fits(HellhoundMove candidate, LivingEntity target, double distance) {
        double reach = mob.kind().reach();
        return switch (candidate) {
            case POUNCE -> !mob.getTactics().isOutOfReach() && distance > reach + 1 && distance < POUNCE_FARTHEST
                    && Math.abs(target.getY() - mob.getY()) < 1.5 && mob.mayGoTo(target.position());
            case BREATH -> distance < mob.kind().mouth() + FIRE_REACH - 1 && Math.abs(target.getY() - mob.getY()) < FIRE_HEIGHT;
            case HOWL -> distance > reach && isPackCalm();
        };
    }

    /** Whether there is a pack to make furious, and nobody has done that already. */
    private boolean isPackCalm() {
        List<AetherBaseMob> pack = pack();
        return pack.stream().filter(member -> member.getTarget() != null).count() >= PACK && pack.stream().noneMatch(member -> member.getTactics().isFurious()
                || member instanceof Hellhound other && other != mob && other.isHowling());
    }

    private List<AetherBaseMob> pack() {
        Squad squad = mob.getSquad();
        if (squad == null) return List.of();
        return squad.members().stream().filter(member -> member.isAlive() && member.distanceTo(mob) <= HOWL_RANGE).toList();
    }

    boolean isHowling() {
        return isDoing(HellhoundMove.HOWL);
    }

    @Override
    protected int warning(HellhoundMove chosen, LivingEntity target) {
        return chosen == HellhoundMove.HOWL ? 0 : chosen.actsAt();
    }

    @Override
    protected @Nullable Telegraph begin(HellhoundMove chosen, LivingEntity target) {
        Telegraph area = switch (chosen) {
            case POUNCE -> {
                mob.sound(Sound.ENTITY_WOLF_BIG_GROWL, 1, 0.6f);
                impact = target.position();
                yield Telegraph.circle(mob.location(impact), POUNCE_RADIUS * mob.size());
            }
            case BREATH -> {
                burnt.clear();
                mob.sound(Sound.ENTITY_BLAZE_AMBIENT, 1.2f, 0.5f);
                yield Telegraph.cone(mouth(), FIRE_REACH * mob.size(), HellhoundMove.breathAngle(), mob.facing()).style(TelegraphStyle.FIRE);
            }
            case HOWL -> null;
        };
        return area == null ? null : area.by(mob.getBukkitLivingEntity()).charge(chosen.actsAt()).show();
    }

    @Override
    protected void act(HellhoundMove current, int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        switch (current) {
            case POUNCE -> pounce(tick, target, area);
            case BREATH -> breathe(tick, target, area);
            case HOWL -> howl(tick, target);
        }
    }

    @Override
    protected void breakOff(HellhoundMove current) {
    }

    private void pounce(int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        if (target != null && tick < HellhoundMove.POUNCE_AIMS_UNTIL) {
            mob.turnTo(target);
            impact = target.position();
            if (area != null) area.move(mob.location(impact));
        }
        if (tick < HellhoundMove.LEAPS_AT) return;
        int flight = HellhoundMove.LANDS_AT - HellhoundMove.LEAPS_AT;
        if (tick == HellhoundMove.LEAPS_AT) {
            Vec3 way = impact.subtract(mob.position()).multiply(1, 0, 1);
            // It lands with its paws on them, and not with its belly.
            double far = Math.max(0, way.length() - (mob.kind().reach() - 1) * mob.size());
            leap = way.normalize().scale(far / flight);
            mob.setDeltaMovement(leap.x, GRAVITY * flight / 2, leap.z);
            mob.setOnGround(false);
            mob.needsSync = true;
            mob.sound(Sound.ENTITY_WOLF_BIG_GROWL, 1.2f, 0.9f);
        } else if (tick < HellhoundMove.LANDS_AT) {
            mob.setDeltaMovement(leap.x, mob.getDeltaMovement().y, leap.z);
            mob.resetFallDistance();
        } else if (tick == HellhoundMove.LANDS_AT) {
            mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
            land();
        }
    }

    private void land() {
        double radius = POUNCE_RADIUS * mob.size();
        // A wall or a ledge can have stopped it.
        double away = impact.subtract(mob.position()).horizontalDistance();
        if (away > mob.kind().reach() * mob.size() + radius) return;
        mob.sound(Sound.ENTITY_GENERIC_BIG_FALL, 1, 0.7f);
        Location place = mob.location(impact.add(0, 0.2, 0));
        place.getWorld().spawnParticle(Particle.ASH, place, 40, radius / 2, 0.2, radius / 2, 0);
        place.getWorld().spawnParticle(Particle.FLAME, place, 14, radius / 2, 0.1, radius / 2, 0.03);
        for (LivingEntity victim : mob.enemies(impact, radius, POUNCE_HEIGHT)) {
            mob.hurt(victim, POUNCE_DAMAGE, mob.getTactics().damageType(), 0.5);
        }
    }

    private void breathe(int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        if (target != null && tick < HellhoundMove.BREATH_AIMS_UNTIL) {
            mob.turnTo(target);
            if (area != null) {
                area.face(mob.facing());
                area.move(mouth());
            }
        }
        if (tick < HellhoundMove.BREATH.actsAt() || tick > HellhoundMove.BREATH_ENDS) return;
        if (tick == HellhoundMove.BREATH.actsAt()) {
            mob.sound(Sound.ENTITY_BLAZE_SHOOT, 1.2f, 0.6f);
        }
        if (tick % 4 == 0) mob.sound(Sound.BLOCK_FIRE_AMBIENT, 1.5f, 0.8f);
        Location mouth = mouth();
        Vector ahead = mob.facing();
        // Turning by a negative angle goes from the front to the right.
        Vector way = ahead.clone().rotateAroundY(-Math.toRadians(HellhoundMove.headAt(tick)));
        flames(tick, mouth.clone().add(0, mob.kind().mouth() * 0.35 * mob.size(), 0), way);
        double reach = FIRE_REACH * mob.size();
        for (LivingEntity victim : mob.enemies(new Vec3(mouth.getX(), mouth.getY(), mouth.getZ()), reach, FIRE_HEIGHT)) {
            double x = victim.getX() - mouth.getX(), z = victim.getZ() - mouth.getZ();
            double forward = x * ahead.getX() + z * ahead.getZ(), right = -x * ahead.getZ() + z * ahead.getX();
            if (!HellhoundMove.burns(tick, forward, right, reach) || !mob.getSensing().hasLineOfSight(victim) || !burnt.add(victim.getUUID())) continue;
            if (mob.hurt(victim, FIRE_DAMAGE, CraftPDamageType.MAGIC, 0.2)) burn(victim);
        }
    }

    /** They fly as far as the fire burns. */
    private void flames(int tick, Location from, Vector way) {
        double speed = 0.09 * FIRE_REACH * mob.size();
        for (int i = 0; i < 9; i++) {
            Vector spread = new Vector(random(0.22), random(0.12) - 0.1, random(0.22)).add(way);
            from.getWorld().spawnParticle(Particle.FLAME, from, 0, spread.getX(), spread.getY(), spread.getZ(), speed * (0.6 + Math.abs(random(0.4))));
        }
        from.getWorld().spawnParticle(Particle.SMOKE, from, 0, way.getX(), way.getY() + 0.1, way.getZ(), speed * 0.7);
        if (tick % 3 == 0) from.getWorld().spawnParticle(Particle.LAVA, from, 1);
    }

    private double random(double most) {
        return (mob.getRandom().nextDouble() * 2 - 1) * most;
    }

    private void burn(LivingEntity victim) {
        EffectData burning = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(BURNING);
        if (burning != null) ((org.bukkit.entity.LivingEntity) victim.getBukkitEntity()).addEffect(mob.getBukkitLivingEntity(), burning, BURNING_TICKS, 1);
    }

    private void howl(int tick, @Nullable LivingEntity target) {
        if (target != null && tick < 8) mob.turnTo(target);
        if (tick != HellhoundMove.HOWL.actsAt()) return;
        mob.sound(Sound.ENTITY_WOLF_BIG_AMBIENT, 2.5f, 0.6f);
        mob.sound(Sound.ENTITY_RAVAGER_ROAR, 1.2f, 0.7f);
        for (AetherBaseMob member : pack()) member.getTactics().enrage(FURY_TICKS);
    }

    /** On the ground below its mouth. */
    private Location mouth() {
        Location feet = mob.getBukkitEntity().getLocation();
        return feet.add(mob.facing().multiply(mob.kind().mouth() * mob.size()));
    }
}
