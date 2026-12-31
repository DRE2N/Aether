package de.erethon.aether.creature.orc;

import de.erethon.aether.ai.tactics.Squad;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.moves.KeepAwayGoal;
import de.erethon.aether.creature.moves.MoveGoal;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/** Everything an {@link Orc} does besides ordinary blows. */
final class OrcGoal extends MoveGoal<Orc, OrcMove> {

    private static final int PAUSE = 50;
    /** He has no ordinary blows in between. */
    private static final int SHAMAN_PAUSE = 25;
    /** Length of the animation. */
    private static final int STAGGER_TICKS = 18;

    private static final double LEAP_FARTHEST = 9;
    private static final double LEAP_RADIUS = 1.6;
    private static final double LEAP_DAMAGE = 1.4;
    /** Low, because his body also rises in the animation. */
    private static final double LEAP_SPEED_UP = 0.26;

    /** From his middle to where the trunk hits the ground. */
    private static final double SLAM_AHEAD = 2.3;
    private static final double SLAM_RADIUS = 2;
    private static final double SLAM_DAMAGE = 1.7;
    private static final double SLAM_KNOCKBACK = 0.5;

    private static final double BASH_REACH = 2.6;
    /** So close he comes behind the shield, and so far away he begins. */
    private static final double BASH_CLOSE = 1.5;
    private static final double BASH_FARTHEST = 3.6;
    private static final double BASH_ANGLE = 100;
    private static final double BASH_DAMAGE = 0.7;
    private static final double BASH_KNOCKBACK = 1.1;

    private static final double CALL_RANGE = 16;
    private static final int FURY_TICKS = 160;
    /** So many have to fight before the chief calls. */
    private static final int WARRIORS = 2;

    private static final double SPIRIT_RADIUS = 1.7;
    private static final double SPIRIT_DAMAGE = 1.1;
    private static final double MEND_RANGE = 14;
    private static final double MEND_BELOW = 0.65;
    private static final double MEND_SHARE = 0.2;
    private static final double SHOVE_WIDTH = 1.6;
    private static final double SHOVE_DAMAGE = 0.6;
    private static final double SHOVE_KNOCKBACK = 1;
    /** From his middle to the spirit in the staff that he holds up. */
    private static final double STAFF_AHEAD = 0.4;
    private static final double STAFF_HEIGHT = 3.4;

    private static final double HEIGHT = 2;

    private Vec3 impact = Vec3.ZERO;
    private Vec3 way = Vec3.ZERO;
    private @Nullable AetherBaseMob patient;

    OrcGoal(Orc mob, OrcKind kind) {
        super(mob, kind == OrcKind.SHAMAN ? SHAMAN_PAUSE : PAUSE, kind.moves());
    }

    @Override
    protected int staggerTicks() {
        return STAGGER_TICKS;
    }

    @Override
    protected void soundStagger() {
        mob.sound(Sound.ENTITY_PIGLIN_BRUTE_HURT, 1.4f, 0.6f);
    }

    @Override
    protected boolean fits(OrcMove candidate, LivingEntity target, double distance) {
        boolean level = Math.abs(target.getY() - mob.getY()) < HEIGHT;
        return switch (candidate) {
            case LEAP -> level && distance > mob.kind().reach() + 1 && distance < LEAP_FARTHEST && !mob.getTactics().isOutOfReach() && mob.mayGoTo(target.position());
            case SLAM -> level && distance < SLAM_AHEAD + SLAM_RADIUS - 0.5;
            case BASH -> level && distance < BASH_FARTHEST && mob.mayGoTo(target.position());
            case CALL -> distance > mob.kind().reach() && isTribeCalm();
            case SPIRIT -> distance < KeepAwayGoal.FARTHEST + 2 && mob.ground(target.position()) != null;
            case MEND -> mostHurt() != null;
            case SHOVE -> level && distance < mob.kind().reach();
        };
    }

    /** Whether there is somebody to make furious, and nobody has done that already. */
    private boolean isTribeCalm() {
        List<AetherBaseMob> tribe = tribe(CALL_RANGE);
        return tribe.stream().filter(member -> member.getTarget() != null).count() >= WARRIORS && tribe.stream().noneMatch(member -> member.getTactics().isFurious());
    }

    private List<AetherBaseMob> tribe(double range) {
        Squad squad = mob.getSquad();
        return squad == null ? List.of() : squad.members().stream().filter(member -> member.isAlive() && member.distanceTo(mob) <= range).toList();
    }

    /** Another one of the tribe who needs help and can be seen, or null. */
    private @Nullable AetherBaseMob mostHurt() {
        return tribe(MEND_RANGE).stream().filter(member -> member != mob && health(member) < MEND_BELOW && mob.getSensing().hasLineOfSight(member))
                .min(Comparator.comparingDouble(OrcGoal::health)).orElse(null);
    }

    private static double health(LivingEntity member) {
        return member.getHealth() / member.getMaxHealth();
    }

    @Override
    protected int warning(OrcMove chosen, LivingEntity target) {
        return chosen.actsAt();
    }

    @Override
    protected @Nullable Telegraph begin(OrcMove chosen, LivingEntity target) {
        double size = mob.size();
        Telegraph area = switch (chosen) {
            case LEAP -> {
                mob.sound(Sound.ENTITY_PIGLIN_BRUTE_ANGRY, 1.2f, 0.7f);
                impact = target.position();
                yield Telegraph.circle(mob.location(impact), LEAP_RADIUS * size).style(TelegraphStyle.BLOOD);
            }
            case SLAM -> {
                mob.sound(Sound.ENTITY_PIGLIN_BRUTE_ANGRY, 1.2f, 0.5f);
                yield Telegraph.circle(mob.location(ahead(SLAM_AHEAD)), SLAM_RADIUS * size).style(TelegraphStyle.QUAKE);
            }
            case BASH -> {
                mob.turnTo(target);
                mob.sound(Sound.ITEM_ARMOR_EQUIP_IRON, 1.2f, 0.6f);
                yield Telegraph.cone(feet(), BASH_REACH * size, BASH_ANGLE, mob.facing()).style(TelegraphStyle.STEEL);
            }
            case CALL -> null;
            case SPIRIT -> {
                mob.sound(Sound.PARTICLE_SOUL_ESCAPE, 2, 0.6f);
                aimSpirit(target);
                yield Telegraph.circle(mob.location(impact), SPIRIT_RADIUS * size).style(TelegraphStyle.STORM);
            }
            case MEND -> {
                patient = mostHurt();
                mob.sound(Sound.PARTICLE_SOUL_ESCAPE, 2, 1);
                yield null;
            }
            case SHOVE -> {
                mob.turnTo(target);
                yield Telegraph.lane(feet(), mob.facing(), mob.kind().reach() * size, SHOVE_WIDTH * size).style(TelegraphStyle.STORM);
            }
        };
        return area == null ? null : area.by(mob.getBukkitLivingEntity()).charge(chosen.actsAt()).show();
    }

    @Override
    protected void act(OrcMove current, int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        switch (current) {
            case LEAP -> leap(tick, target, area);
            case SLAM -> slam(tick, target, area);
            case BASH -> bash(tick, target, area);
            case CALL -> call(tick);
            case SPIRIT -> spirit(tick, target, area);
            case MEND -> mend(tick);
            case SHOVE -> shove(tick);
        }
    }

    private void leap(int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        if (target != null && tick < OrcMove.LEAP_AIMS_UNTIL) {
            mob.turnTo(target);
            impact = target.position();
            if (area != null) area.move(mob.location(impact));
        }
        if (tick < OrcMove.LEAPS_AT) return;
        int lands = OrcMove.LANDS_AT;
        if (tick == OrcMove.LEAPS_AT) {
            Vec3 there = impact.subtract(mob.position()).multiply(1, 0, 1);
            // The axes hit them, and not his feet.
            double far = Math.max(0, there.length() - (mob.kind().reach() - 0.6) * mob.size());
            way = there.normalize().scale(far / (lands - tick));
            mob.setDeltaMovement(way.x, LEAP_SPEED_UP, way.z);
            mob.setOnGround(false);
            mob.needsSync = true;
            mob.sound(Sound.ENTITY_PIGLIN_BRUTE_ANGRY, 1.4f, 0.9f);
        } else if (tick < lands) {
            mob.setDeltaMovement(way.x, mob.getDeltaMovement().y, way.z);
            mob.resetFallDistance();
        } else if (tick == lands) {
            mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
        } else if (tick == OrcMove.LEAP.actsAt()) {
            // A wall or a ledge can have stopped him.
            if (impact.subtract(mob.position()).horizontalDistance() <= (mob.kind().reach() + LEAP_RADIUS) * mob.size()) strike(impact, LEAP_RADIUS, LEAP_DAMAGE, 0.4);
        }
    }

    private void slam(int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        if (target != null && tick < OrcMove.SLAM_AIMS_UNTIL) {
            mob.turnTo(target);
            if (area != null) area.move(mob.location(ahead(SLAM_AHEAD)));
        }
        if (tick == OrcMove.SLAM.actsAt()) strike(ahead(SLAM_AHEAD), SLAM_RADIUS, SLAM_DAMAGE, SLAM_KNOCKBACK);
    }

    /** A weapon hits the ground. */
    private void strike(Vec3 middle, double radius, double damage, double knockback) {
        double wide = radius * mob.size();
        Location place = mob.location(middle);
        mob.sound(Sound.ENTITY_GENERIC_BIG_FALL, 1.4f, 0.6f);
        mob.sound(Sound.ITEM_MACE_SMASH_GROUND, 0.8f, 0.8f);
        Location below = place.clone().subtract(0, 0.5, 0);
        place.getWorld().spawnParticle(Particle.BLOCK, place.clone().add(0, 0.15, 0), 45, wide / 2, 0.1, wide / 2,
                (below.getBlock().isSolid() ? below.getBlock().getType() : Material.DIRT).createBlockData());
        for (LivingEntity victim : mob.enemies(middle, wide, HEIGHT)) mob.hurt(victim, damage, mob.getTactics().damageType(), knockback);
    }

    private void bash(int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        int stands = OrcMove.BASH_STANDS_AT;
        if (tick == OrcMove.BASH_STEPS_AT) {
            double far = target == null ? 0 : Math.max(0, mob.distanceOnGround(target) - BASH_CLOSE * mob.size());
            way = direction().scale(Math.min(far, (BASH_FARTHEST - BASH_CLOSE) * mob.size()) / (stands - tick));
        }
        if (tick >= OrcMove.BASH_STEPS_AT && tick < stands) mob.setDeltaMovement(way.x, mob.getDeltaMovement().y, way.z);
        if (tick == stands) mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
        if (area != null && tick <= OrcMove.BASH.actsAt()) area.move(feet());
        if (tick != OrcMove.BASH.actsAt()) return;
        mob.sound(Sound.ITEM_SHIELD_BLOCK, 1.4f, 0.6f);
        Vec3 ahead = direction();
        for (LivingEntity victim : mob.enemies(mob.position(), BASH_REACH * mob.size(), HEIGHT)) {
            Vec3 there = victim.position().subtract(mob.position()).multiply(1, 0, 1);
            if (there.length() > 0.8 && Math.toDegrees(Math.acos(Math.clamp(there.normalize().dot(ahead), -1, 1))) > BASH_ANGLE / 2) continue;
            mob.hurt(victim, BASH_DAMAGE, mob.getTactics().damageType(), BASH_KNOCKBACK);
        }
    }

    private void call(int tick) {
        if (tick != OrcMove.CALL.actsAt()) return;
        mob.sound(Sound.ENTITY_RAVAGER_ROAR, 2, 0.8f);
        mob.sound(Sound.EVENT_RAID_HORN, 6, 0.8f);
        for (AetherBaseMob member : tribe(CALL_RANGE)) member.getTactics().enrage(FURY_TICKS);
    }

    private void aimSpirit(LivingEntity target) {
        Vec3 below = mob.ground(target.position());
        impact = below == null ? target.position() : below;
    }

    private void spirit(int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        if (target != null && tick < OrcMove.SPIRIT_AIMS_UNTIL) {
            mob.turnTo(target);
            aimSpirit(target);
            if (area != null) area.move(mob.location(impact));
        }
        int strikes = OrcMove.SPIRIT.actsAt();
        if (tick >= OrcMove.SPIRIT_LEAVES_AT && tick < strikes) {
            double share = (tick - OrcMove.SPIRIT_LEAVES_AT + 1.0) / (strikes - OrcMove.SPIRIT_LEAVES_AT);
            souls(staff().lerp(impact, share), 6, 0.15);
        }
        if (tick != strikes) return;
        Location place = mob.location(impact);
        place.getWorld().playSound(place, Sound.ENTITY_VEX_CHARGE, SoundCategory.HOSTILE, 1.4f, 0.6f);
        double wide = SPIRIT_RADIUS * mob.size();
        place.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, place.clone().add(0, 0.2, 0), 40, wide / 2, 0.1, wide / 2, 0.06);
        place.getWorld().spawnParticle(Particle.SOUL, place.clone().add(0, 0.3, 0), 14, wide / 2, 0.2, wide / 2, 0.08);
        for (LivingEntity victim : mob.enemies(impact, wide, HEIGHT)) mob.hurt(victim, SPIRIT_DAMAGE, CraftPDamageType.MAGIC, 0);
    }

    private void mend(int tick) {
        if (patient == null || !patient.isAlive()) return;
        if (tick < OrcMove.MEND.actsAt()) mob.turnTo(patient);
        if (tick != OrcMove.MEND.actsAt()) return;
        Vec3 from = staff(), to = patient.position().add(0, patient.getBbHeight() / 2, 0);
        int steps = (int) Math.ceil(from.distanceTo(to) * 2);
        for (int i = 0; i <= steps; i++) souls(from.lerp(to, (double) i / steps), 2, 0.05);
        Location place = mob.location(to);
        place.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, place, 20, 0.5, 0.8, 0.5, 0);
        place.getWorld().playSound(place, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.HOSTILE, 1, 1.4f);
        patient.heal((float) (patient.getMaxHealth() * MEND_SHARE));
    }

    private void shove(int tick) {
        if (tick != OrcMove.SHOVE.actsAt()) return;
        mob.sound(Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.7f);
        Vec3 ahead = direction();
        for (LivingEntity victim : mob.enemies(mob.position(), mob.kind().reach() * mob.size(), HEIGHT)) {
            Vec3 there = victim.position().subtract(mob.position()).multiply(1, 0, 1);
            double aside = Math.abs(there.x * ahead.z - there.z * ahead.x);
            if (there.dot(ahead) < 0 || aside > (SHOVE_WIDTH * mob.size() + victim.getBbWidth()) / 2) continue;
            mob.hurt(victim, SHOVE_DAMAGE, mob.getTactics().damageType(), SHOVE_KNOCKBACK);
        }
    }

    private void souls(Vec3 place, int count, double spread) {
        Location there = mob.location(place);
        there.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, there, count, spread, spread, spread, 0.01);
    }

    private Location feet() {
        return mob.getBukkitEntity().getLocation();
    }

    private Vec3 direction() {
        var facing = mob.facing();
        return new Vec3(facing.getX(), 0, facing.getZ());
    }

    private Vec3 ahead(double distance) {
        return mob.position().add(direction().scale(distance * mob.size()));
    }

    private Vec3 staff() {
        return ahead(STAFF_AHEAD).add(0, STAFF_HEIGHT * mob.size(), 0);
    }

    @Override
    protected void breakOff(OrcMove current) {
        patient = null;
    }

    @Override
    public void stop() {
        super.stop();
        patient = null;
    }
}
