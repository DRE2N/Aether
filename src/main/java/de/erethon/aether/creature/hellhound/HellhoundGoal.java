package de.erethon.aether.creature.hellhound;

import de.erethon.aether.ai.tactics.Cues;
import de.erethon.aether.ai.tactics.Squad;
import de.erethon.aether.ai.tactics.Tactician;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.PlayerCombatTracker;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.api.EffectData;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything a {@link Hellhound} does besides biting. The area is shown before, and the animations are made for exactly these ticks. */
final class HellhoundGoal extends Goal {

    private static final int CHECK_TICKS = 5;
    /** Between two moves it bites. */
    private static final int PAUSE = 50;
    /** After this many ticks at most it does something for the first time in a fight. */
    private static final int FIRST_PAUSE = 60;
    private static final float TURNING = 14;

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

    private final Hellhound hound;
    private final Map<HellhoundMove, Integer> rested = new EnumMap<>(HellhoundMove.class);
    private final Set<UUID> burnt = new HashSet<>();
    private @Nullable HellhoundMove move;
    private int tick;
    private int nextCheck;
    private int nextMove;
    private boolean inFight;
    private boolean interrupted;
    /** Ticks until it has caught itself, or 0 if nothing has thrown it. */
    private int staggers;
    private Vec3 leap = Vec3.ZERO;
    private Vec3 impact = Vec3.ZERO;
    private @Nullable Telegraph area;

    HellhoundGoal(Hellhound hound) {
        this.hound = hound;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        if (hound.tickCount < nextCheck) return false;
        nextCheck = hound.tickCount + CHECK_TICKS;
        LivingEntity target = hound.getTarget();
        if (target == null) {
            inFight = false;
            return false;
        }
        if (!inFight) {
            inFight = true;
            nextMove = hound.tickCount + hound.getRandom().nextInt(FIRST_PAUSE);
        }
        if (hound.tickCount < nextMove || !hound.onGround() || Tactician.isStunned(hound) || !hound.getSensing().hasLineOfSight(target)) return false;
        List<HellhoundMove> possible = new ArrayList<>();
        for (HellhoundMove candidate : hound.kind().moves()) {
            if (hound.tickCount >= rested.getOrDefault(candidate, 0) && fits(candidate, target)) possible.add(candidate);
        }
        if (possible.isEmpty()) return false;
        HellhoundMove chosen = possible.get(hound.getRandom().nextInt(possible.size()));
        if (!reserve(chosen, target)) return false;
        move = chosen;
        return true;
    }

    private boolean fits(HellhoundMove candidate, LivingEntity target) {
        double distance = Math.hypot(target.getX() - hound.getX(), target.getZ() - hound.getZ()) / hound.size();
        double reach = hound.kind().reach();
        return switch (candidate) {
            case POUNCE -> !hound.getTactics().isOutOfReach() && distance > reach + 1 && distance < POUNCE_FARTHEST
                    && Math.abs(target.getY() - hound.getY()) < 1.5 && hound.mayGoTo(target.position());
            case BREATH -> distance < hound.kind().mouth() + FIRE_REACH - 1 && Math.abs(target.getY() - hound.getY()) < FIRE_HEIGHT;
            case HOWL -> distance > reach && isPackCalm();
        };
    }

    /** Whether there is a pack to make furious, and nobody has done that already. */
    private boolean isPackCalm() {
        List<AetherBaseMob> pack = pack();
        return pack.stream().filter(member -> member.getTarget() != null).count() >= PACK && pack.stream().noneMatch(member -> member.getTactics().isFurious()
                || member instanceof Hellhound other && other != hound && other.isHowling());
    }

    private List<AetherBaseMob> pack() {
        Squad squad = hound.getSquad();
        if (squad == null) return List.of();
        return squad.members().stream().filter(member -> member.isAlive() && member.distanceTo(hound) <= HOWL_RANGE).toList();
    }

    boolean isHowling() {
        return move == HellhoundMove.HOWL && staggers == 0;
    }

    /** Nobody has to watch two warnings at once, unless they belong to an encounter that was made for that. */
    private boolean reserve(HellhoundMove chosen, LivingEntity target) {
        return chosen == HellhoundMove.HOWL || hound.isEncounterMob() || !(target instanceof Player player)
                || PlayerCombatTracker.getInstance().tryBeginWindup(player.getUUID(), hound.getUUID(), chosen.actsAt());
    }

    @Override
    public boolean canContinueToUse() {
        return move != null;
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        tick = 0;
        interrupted = false;
        staggers = 0;
        burnt.clear();
        rested.put(move, hound.tickCount + move.rest());
        hound.getNavigation().stop();
        hound.play(move.animation(), 3);
        LivingEntity target = hound.getTarget();
        switch (move) {
            case POUNCE -> {
                sound(Sound.ENTITY_WOLF_BIG_GROWL, 1, 0.6f);
                impact = target.position();
                area = Telegraph.circle(target.getBukkitEntity().getLocation(), POUNCE_RADIUS * hound.size());
            }
            case BREATH -> {
                sound(Sound.ENTITY_BLAZE_AMBIENT, 1.2f, 0.5f);
                area = Telegraph.cone(mouth(), FIRE_REACH * hound.size(), HellhoundMove.breathAngle(), hound.facing()).style(TelegraphStyle.FIRE);
            }
            case HOWL -> area = null;
        }
        if (area != null) area.by(hound.getBukkitLivingEntity()).charge(move.actsAt()).show();
        Cues.flash(hound);
    }

    @Override
    public void stop() {
        move = null;
        if (area != null) area.close();
        area = null;
        nextMove = hound.tickCount + PAUSE + hound.getRandom().nextInt(PAUSE);
        PlayerCombatTracker.getInstance().releaseWindup(hound.getUUID());
    }

    /** It has to be hit before it howls. Nothing else stops it but a stun. */
    void onHurt() {
        if (isHowling() && tick < HellhoundMove.HOWL.actsAt()) interrupted = true;
    }

    @Override
    public void tick() {
        LivingEntity target = hound.getTarget();
        if (staggers > 0) {
            if (--staggers == 0) move = null;
            return;
        }
        if (interrupted || Tactician.isStunned(hound)) {
            stagger();
            return;
        }
        switch (move) {
            case POUNCE -> pounce(target);
            case BREATH -> breathe(target);
            case HOWL -> howl(target);
        }
        if (++tick >= move.ticks()) move = null;
    }

    /** It is thrown out of what it was doing and stands there for a moment. */
    private void stagger() {
        interrupted = false;
        staggers = STAGGER_TICKS;
        if (area != null) area.close();
        PlayerCombatTracker.getInstance().releaseWindup(hound.getUUID());
        hound.setDeltaMovement(0, hound.getDeltaMovement().y, 0);
        hound.play("stagger", 1);
        sound(Sound.ENTITY_WOLF_BIG_WHINE, 1.2f, 0.7f);
    }

    private void pounce(@Nullable LivingEntity target) {
        if (target != null && tick < HellhoundMove.POUNCE_AIMS_UNTIL) {
            turnTo(target);
            impact = target.position();
            if (area != null) area.move(target.getBukkitEntity().getLocation());
        }
        if (tick < HellhoundMove.LEAPS_AT) return;
        int flight = HellhoundMove.LANDS_AT - HellhoundMove.LEAPS_AT;
        if (tick == HellhoundMove.LEAPS_AT) {
            Vec3 way = impact.subtract(hound.position()).multiply(1, 0, 1);
            // It lands with its paws on them, and not with its belly.
            double far = Math.max(0, way.length() - (hound.kind().reach() - 1) * hound.size());
            leap = way.normalize().scale(far / flight);
            hound.setDeltaMovement(leap.x, GRAVITY * flight / 2, leap.z);
            hound.setOnGround(false);
            hound.needsSync = true;
            sound(Sound.ENTITY_WOLF_BIG_GROWL, 1.2f, 0.9f);
        } else if (tick < HellhoundMove.LANDS_AT) {
            hound.setDeltaMovement(leap.x, hound.getDeltaMovement().y, leap.z);
            hound.resetFallDistance();
        } else if (tick == HellhoundMove.LANDS_AT) {
            hound.setDeltaMovement(0, hound.getDeltaMovement().y, 0);
            land();
        }
    }

    private void land() {
        PlayerCombatTracker.getInstance().releaseWindup(hound.getUUID());
        double radius = POUNCE_RADIUS * hound.size();
        // A wall or a ledge can have stopped it.
        double away = impact.subtract(hound.position()).horizontalDistance();
        if (away > hound.kind().reach() * hound.size() + radius) return;
        sound(Sound.ENTITY_GENERIC_BIG_FALL, 1, 0.7f);
        Location place = new Location(hound.getBukkitEntity().getWorld(), impact.x, impact.y + 0.2, impact.z);
        place.getWorld().spawnParticle(Particle.ASH, place, 40, radius / 2, 0.2, radius / 2, 0);
        place.getWorld().spawnParticle(Particle.FLAME, place, 14, radius / 2, 0.1, radius / 2, 0.03);
        for (LivingEntity victim : enemies(impact, radius, POUNCE_HEIGHT)) {
            if (victim.position().subtract(impact).horizontalDistance() > radius + victim.getBbWidth() / 2) continue;
            hurt(victim, POUNCE_DAMAGE, hound.getTactics().damageType(), 0.5);
        }
    }

    private void breathe(@Nullable LivingEntity target) {
        if (target != null && tick < HellhoundMove.BREATH_AIMS_UNTIL) {
            turnTo(target);
            if (area != null) {
                area.face(hound.facing());
                area.move(mouth());
            }
        }
        if (tick < HellhoundMove.BREATH.actsAt() || tick > HellhoundMove.BREATH_ENDS) return;
        if (tick == HellhoundMove.BREATH.actsAt()) {
            PlayerCombatTracker.getInstance().releaseWindup(hound.getUUID());
            sound(Sound.ENTITY_BLAZE_SHOOT, 1.2f, 0.6f);
        }
        if (tick % 4 == 0) sound(Sound.BLOCK_FIRE_AMBIENT, 1.5f, 0.8f);
        Location mouth = mouth();
        Vector ahead = hound.facing();
        // Turning by a negative angle goes from the front to the right.
        Vector way = ahead.clone().rotateAroundY(-Math.toRadians(HellhoundMove.headAt(tick)));
        flames(mouth.clone().add(0, hound.kind().mouth() * 0.35 * hound.size(), 0), way);
        double reach = FIRE_REACH * hound.size();
        for (LivingEntity victim : enemies(new Vec3(mouth.getX(), mouth.getY(), mouth.getZ()), reach, FIRE_HEIGHT)) {
            double x = victim.getX() - mouth.getX(), z = victim.getZ() - mouth.getZ();
            double forward = x * ahead.getX() + z * ahead.getZ(), right = -x * ahead.getZ() + z * ahead.getX();
            if (!HellhoundMove.burns(tick, forward, right, reach) || !hound.getSensing().hasLineOfSight(victim) || !burnt.add(victim.getUUID())) continue;
            if (hurt(victim, FIRE_DAMAGE, CraftPDamageType.MAGIC, 0.2)) burn(victim);
        }
    }

    /** They fly as far as the fire burns. */
    private void flames(Location from, Vector way) {
        double speed = 0.09 * FIRE_REACH * hound.size();
        for (int i = 0; i < 9; i++) {
            Vector spread = new Vector(random(0.22), random(0.12) - 0.1, random(0.22)).add(way);
            from.getWorld().spawnParticle(Particle.FLAME, from, 0, spread.getX(), spread.getY(), spread.getZ(), speed * (0.6 + Math.abs(random(0.4))));
        }
        from.getWorld().spawnParticle(Particle.SMOKE, from, 0, way.getX(), way.getY() + 0.1, way.getZ(), speed * 0.7);
        if (tick % 3 == 0) from.getWorld().spawnParticle(Particle.LAVA, from, 1);
    }

    private double random(double most) {
        return (hound.getRandom().nextDouble() * 2 - 1) * most;
    }

    private void burn(LivingEntity victim) {
        EffectData burning = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(BURNING);
        if (burning != null) ((org.bukkit.entity.LivingEntity) victim.getBukkitEntity()).addEffect(hound.getBukkitLivingEntity(), burning, BURNING_TICKS, 1);
    }

    private void howl(@Nullable LivingEntity target) {
        if (target != null && tick < 8) turnTo(target);
        if (tick != HellhoundMove.HOWL.actsAt()) return;
        sound(Sound.ENTITY_WOLF_BIG_AMBIENT, 2.5f, 0.6f);
        sound(Sound.ENTITY_RAVAGER_ROAR, 1.2f, 0.7f);
        for (AetherBaseMob member : pack()) member.getTactics().enrage(FURY_TICKS);
    }

    private List<LivingEntity> enemies(Vec3 middle, double radius, double height) {
        return hound.level().getEntitiesOfClass(LivingEntity.class, AABB.ofSize(middle, 0, 0, 0).inflate(radius + 1, height, radius + 1), hound::isValidCombatTarget);
    }

    private boolean hurt(LivingEntity victim, double share, CraftPDamageType type, double knockback) {
        var source = hound.damageSources().mobAttack(hound);
        float damage = (float) (hound.getAttributeValue(type.advantage) * share);
        if (!victim.hurtServer((ServerLevel) hound.level(), source, damage, type)) return false;
        victim.knockback(knockback, hound.getX() - victim.getX(), hound.getZ() - victim.getZ(), source, damage, hound, EntityKnockbackEvent.Cause.ENTITY_ATTACK);
        return true;
    }

    private void turnTo(LivingEntity target) {
        float wanted = (float) Math.toDegrees(Math.atan2(hound.getX() - target.getX(), target.getZ() - hound.getZ()));
        float yaw = Mth.approachDegrees(hound.getYRot(), wanted, TURNING);
        hound.setYRot(yaw);
        hound.setYBodyRot(yaw);
        hound.setYHeadRot(yaw);
    }

    /** On the ground below its mouth. */
    private Location mouth() {
        Location feet = hound.getBukkitEntity().getLocation();
        return feet.add(hound.facing().multiply(hound.kind().mouth() * hound.size()));
    }

    private void sound(Sound sound, float volume, float pitch) {
        hound.getBukkitEntity().getWorld().playSound(hound.getBukkitEntity(), sound, SoundCategory.HOSTILE, volume, pitch);
    }
}
