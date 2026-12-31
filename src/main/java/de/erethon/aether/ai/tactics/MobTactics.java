package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.RangedFighter;
import de.erethon.aether.spawning.EncounterSpawnPlacement;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.pathfinder.AsyncPath;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Sound;
import org.jetbrains.annotations.Nullable;

/** What a mob knows about its situation: whether it can get to its opponent, and from where it could shoot. */
public final class MobTactics {

    /** How far a melee attack reaches from the end of a path, with a bit of room for the last steps. */
    private static final double REACH = 1.35;
    private static final int BLOCKED_TICKS = 20;
    private static final int PROBE_TICKS = 15;
    private static final double AT_PATH_END_SQR = 2.5 * 2.5;
    private static final double SAME_PLACE_SQR = 1.5 * 1.5;

    private static final int NO_SHOT_TICKS = 20;
    private static final int SPOT_TICKS = 80;
    private static final int SPOT_RETRY_TICKS = 40;
    private static final double MIN_SHOT = 6;
    private static final double MAX_SHOT = 14;

    private static final Identifier FURY = Identifier.fromNamespaceAndPath("aether", "fury");
    private static final double FURY_SPEED = 0.15;
    private static final double FURY_DAMAGE = 0.2;
    private static final float SHIELD_SHARE = 0.5f;
    private static final double SHIELD_ARC = 0.4;
    private static final double SIDE_APPROACH = 4.5;
    private static final double DIRECT_DISTANCE = 5;
    private static final double ZIGZAG_WIDTH = 2.5;
    private static final int ZIGZAG_TICKS = 14;
    private static final int HIT_BACK_TICKS = 40;

    private final AetherBaseMob mob;
    private @Nullable Order order;
    private int rushUntil;
    private double approach;
    private boolean zigzag;
    private int furyUntil;
    private @Nullable Telegraph furyArea;
    private @Nullable String action;
    private LivingEntity target;

    private Path request;
    private Vec3 requestedPosition;
    private Vec3 pathEnd;
    private int blockedSince = -1;
    private boolean outOfReach;
    private int nextProbe;

    private int noShotTicks;
    private int nextSpotSearch;
    private int spotUntil;
    private Vec3 firingSpot;

    public MobTactics(AetherBaseMob mob) {
        this.mob = mob;
    }

    /** Whether the opponent stands where no way leads to, and the mob has come as close as it can. */
    public boolean isOutOfReach() {
        return outOfReach && target != null && target == mob.getTarget();
    }

    /** Whether the latest path did not lead to the opponent. */
    public boolean isBlocked() {
        return blockedSince >= 0;
    }

    /** A place with a clear shot that the mob wants to go to. */
    public @Nullable Vec3 firingSpot() {
        return firingSpot;
    }

    public void leaveFiringSpot() {
        firingSpot = null;
        nextSpotSearch = mob.tickCount + SPOT_RETRY_TICKS;
    }

    public boolean isRanged() {
        return EncounterSpawnPlacement.isRanged(mob.getData()) && (mob instanceof RangedFighter || mob.isHolding(Items.BOW) || mob.isHolding(Items.CROSSBOW));
    }

    @Nullable Order order() {
        return mob.tickCount < rushUntil && (order == null || !order.resolute()) ? Order.RUSH : order;
    }

    void setOrder(@Nullable Order order) {
        this.order = order;
    }

    void rushFor(int ticks) {
        rushUntil = mob.tickCount + ticks;
    }

    /** Whether the squad has something else for the mob to do than to attack. */
    public boolean isManeuvering() {
        Order current = order();
        if (current == null || current.attacks() || outOfReach) return false;
        if (current.resolute()) return true;
        LivingEntity opponent = mob.getTarget();
        if (isRanged() || opponent == null) return false;
        if (!mob.isWithinMeleeAttackRange(opponent) || !mob.getSensing().hasLineOfSight(opponent)) return true;
        // Those who wait make room, unless somebody attacks them
        return current.duty() == Order.Duty.CIRCLE && !wasHitRecently();
    }

    private boolean wasHitRecently() {
        return mob.getLastHurtByMob() != null && mob.tickCount - mob.getLastHurtByMobTimestamp() < HIT_BACK_TICKS;
    }

    /** What the mob is doing apart from its order, for the debug view. */
    void setAction(@Nullable String action) {
        this.action = action;
    }

    @Nullable String action() {
        return action;
    }

    public boolean isFurious() {
        return furyUntil > 0;
    }

    public double attackSpeed() {
        Order current = order();
        return current != null && current.attacks() ? current.speed() : 1;
    }

    /** From which side the mob comes, as an angle to the direct way. */
    void setApproach(double approach) {
        this.approach = approach;
    }

    void setZigzag(boolean zigzag) {
        this.zigzag = zigzag;
    }

    /** Where to go next on the way to an opponent who is still some distance away, or null for the direct way. */
    public @Nullable Vec3 detour(LivingEntity opponent) {
        double distance = mob.distanceTo(opponent);
        if (distance < DIRECT_DISTANCE || blockedSince >= 0) return null;
        Vec3 wanted = null;
        Vec3 way = opponent.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
        if (zigzag) {
            double side = (mob.tickCount / ZIGZAG_TICKS + mob.getId()) % 2 == 0 ? ZIGZAG_WIDTH : -ZIGZAG_WIDTH;
            wanted = mob.position().add(way.scale(4)).add(-way.z * side, 0, way.x * side);
        } else if (approach != 0) {
            double angle = Math.atan2(-way.z, -way.x) + approach;
            wanted = opponent.position().add(Math.cos(angle) * SIDE_APPROACH, 0, Math.sin(angle) * SIDE_APPROACH);
        }
        if (wanted == null) return null;
        Vec3 place = TerrainSearch.standingPlace(mob, wanted.x, wanted.y, wanted.z);
        return place != null && mob.mayGoTo(place) ? place : null;
    }

    public boolean isZigzagging() {
        return zigzag;
    }

    public void onStrike() {
        if (mob.getSquad() != null) mob.getSquad().tactician().onStrike(mob);
    }

    /** Faster and stronger for a while. */
    public void enrage(int ticks) {
        if (furyUntil == 0) Cues.sound(mob, Sound.ENTITY_RAVAGER_ROAR, 0.5f, 1.5f);
        furyUntil = mob.tickCount + ticks;
        if (furyArea != null) furyArea.close();
        furyArea = Telegraph.circle(mob.getBukkitEntity().getLocation(), mob.getBbWidth() / 2 + 0.5).by(mob.getBukkitLivingEntity())
                .style(TelegraphStyle.BLOOD).aura().follow(mob.getBukkitLivingEntity()).lasting(ticks).show();
        modify(FURY_SPEED, FURY_DAMAGE);
    }

    private void modify(double speed, double damage) {
        for (var attribute : java.util.List.of(Attributes.MOVEMENT_SPEED, Attributes.ADVANTAGE_PHYSICAL, Attributes.ADVANTAGE_MAGICAL)) {
            AttributeInstance instance = mob.getAttribute(attribute);
            if (instance == null) continue;
            instance.removeModifier(FURY);
            double amount = attribute == Attributes.MOVEMENT_SPEED ? speed : damage;
            if (amount != 0) instance.addTransientModifier(new AttributeModifier(FURY, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private void tickFury() {
        if (furyUntil == 0) return;
        if (mob.tickCount >= furyUntil) {
            furyUntil = 0;
            modify(0, 0);
            if (furyArea != null) furyArea.close();
            furyArea = null;
        }
    }

    /** What is left of the damage if a shield is in the way. */
    public float guard(DamageSource source, float damage) {
        if (mob.getSquad() == null || mob.getSquad().tactician().technique() != Technique.SHIELDS || isRanged()
                || !mob.usesTactics() || !(source.getEntity() instanceof LivingEntity attacker) || Tactician.isStunned(mob)) return damage;
        Vec3 towards = attacker.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
        Vec3 facing = Vec3.directionFromRotation(0, mob.getYHeadRot());
        if (facing.dot(towards) < SHIELD_ARC) return damage;
        Cues.sound(mob, Sound.ITEM_SHIELD_BLOCK, 0.7f, 0.9f);
        return damage * SHIELD_SHARE;
    }

    /** Mobs only do physical or magical damage. */
    public CraftPDamageType damageType() {
        return mob.attackDamageType == CraftPDamageType.MAGIC ? CraftPDamageType.MAGIC : CraftPDamageType.PHYSICAL;
    }

    public void tick() {
        tickFury();
        LivingEntity current = mob.getTarget();
        if (current != target) {
            target = current;
            reset();
        }
        if (target == null || !mob.usesTactics()) return;
        if (isRanged()) {
            lookForShot();
            return;
        }
        evaluate();
        if (outOfReach && request == null && mob.tickCount >= nextProbe) probe();
    }

    private void reset() {
        request = null;
        blockedSince = -1;
        outOfReach = false;
        noShotTicks = 0;
        firingSpot = null;
    }

    /** Learns from a path towards the opponent, which may still be calculated. */
    public void watch(@Nullable Path path, LivingEntity towards) {
        if (path == null || towards != target) return;
        request = path;
        requestedPosition = towards.position();
    }

    /** Checks soon whether there is a way by now. */
    public void probeNow() {
        nextProbe = mob.tickCount;
    }

    private void probe() {
        nextProbe = mob.tickCount + PROBE_TICKS;
        watch(mob.getNavigation().createPath(target, 0), target);
    }

    private void evaluate() {
        if (request != null) {
            Path path = request;
            if (path instanceof AsyncPath pending) {
                if (!pending.isProcessed()) return;
                path = pending.getProcessedPath();
            }
            request = null;
            if (path != null && path.getNodeCount() > 0 && requestedPosition.distanceToSqr(target.position()) <= SAME_PLACE_SQR) {
                pathEnd = path.getEntityPosAtNode(mob, path.getNodeCount() - 1);
                if (canStrikeFrom(pathEnd)) {
                    blockedSince = -1;
                    outOfReach = false;
                } else if (blockedSince < 0) {
                    blockedSince = mob.tickCount;
                }
            }
        }
        if (blockedSince >= 0 && !outOfReach && mob.tickCount - blockedSince >= BLOCKED_TICKS
                && mob.position().subtract(pathEnd).horizontalDistanceSqr() <= AT_PATH_END_SQR) {
            outOfReach = !mob.isWithinMeleeAttackRange(target) || !mob.getSensing().hasLineOfSight(target);
        }
    }

    private boolean canStrikeFrom(Vec3 place) {
        AABB reach = mob.getBoundingBox().move(place.subtract(mob.position())).inflate(REACH, 0, REACH);
        if (!reach.intersects(target.getBoundingBox())) return false;
        Vec3 eyes = place.add(0, mob.getEyeHeight(), 0);
        return TerrainSearch.isClear(mob, eyes, target.getEyePosition()) || TerrainSearch.isClear(mob, eyes, target.getBoundingBox().getCenter());
    }

    private void lookForShot() {
        if (mob.getSensing().hasLineOfSight(target)) {
            noShotTicks = 0;
            firingSpot = null;
            return;
        }
        noShotTicks++;
        if (firingSpot != null) {
            if (mob.tickCount >= spotUntil) leaveFiringSpot();
            return;
        }
        if (noShotTicks < NO_SHOT_TICKS || mob.tickCount < nextSpotSearch || !TerrainSearch.hasBudget()) return;
        nextSpotSearch = mob.tickCount + SPOT_RETRY_TICKS;
        spotUntil = mob.tickCount + SPOT_TICKS;
        Vec3 aim = target.getEyePosition();
        firingSpot = TerrainSearch.best(mob, target.position(), MIN_SHOT, MAX_SHOT, place -> {
            if (!mob.mayGoTo(place) || !TerrainSearch.isClear(mob, place.add(0, mob.getEyeHeight(), 0), aim)) return TerrainSearch.UNSUITABLE;
            // High ground, but not at the other end of the field
            return (place.y - target.getY()) - 0.5 * Math.sqrt(place.distanceToSqr(mob.position()));
        });
    }
}
