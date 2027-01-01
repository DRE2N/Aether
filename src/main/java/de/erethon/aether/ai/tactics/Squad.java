package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.qxl.QxlInstanceScope;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.event.entity.EntityTargetEvent;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Mobs that belong together, such as those of a camp. They call each other for help. The members of an anchored squad
 * also decide together how far they follow somebody away from their home.
 */
public final class Squad {

    /** Mobs fight on without conditions this close to their home. */
    private static final int MIN_CHASE = 24;
    private static final int CHASE_BUFFER = 8;
    /** Beyond that they only follow somebody who is still in the fight, and never further than this. */
    private static final int EXTRA_CHASE = 16;
    private static final int RANGED_SIGHT = 8;
    /** A squad that was called for help goes much further. */
    private static final int HUNT_CHASE = 72;
    private static final int HUNT_TICKS = 20 * 45;
    private static final int KNOWN_SPOT_TICKS = 60;
    private static final int REMEMBER_SPOT_TICKS = 20 * 180;
    private static final int CONTACT_TICKS = 100;
    private static final int HOPELESS_TICKS = 200;
    private static final int UNSEEN_TICKS = 200;
    private static final int RECENTLY_SEEN_TICKS = 100;
    private static final int MAX_TARGET_DISTANCE = 48;

    private static final int ALERT_RANGE = 24;
    private static final int MIN_ALERT_DELAY = 5;
    private static final int MAX_ALERT_DELAY = 20;

    static final int UPDATE_TICKS = 10;
    private static final float HEAL_PER_UPDATE = 0.1f;
    private static final int RETURN_TIMEOUT = 20 * 30;
    private static final int IGNORE_TICKS = 20 * 30;
    private static final double IGNORE_RADIUS = 3;

    private record Alert(LivingEntity target, int at) {
    }

    /** Somebody at a place where the squad cannot get them. It lasts for a while after they have left. */
    private record Ignored(LivingEntity target, Vec3 position, int until) {
        private boolean isStillThere() {
            return target.isAlive() && !target.isRemoved() && position.distanceToSqr(target.position()) <= IGNORE_RADIUS * IGNORE_RADIUS;
        }
    }

    /** How close mobs have to be to each other to fight together without a camp, and how many do at most. */
    private static final double LOOSE_RANGE = 12;
    private static final double LOOSE_HEIGHT = 6;
    private static final int LOOSE_SIZE = 6;
    private static final int LOOSE_TICKS = 20 * 20;

    private static final Map<UUID, Squad> events = new HashMap<>();

    private final boolean anchored;
    /** Whether the squad only exists for a fight. */
    private boolean loose;
    private final Set<AetherBaseMob> members = new LinkedHashSet<>();
    private final Map<AetherBaseMob, Integer> returning = new HashMap<>();
    private final Map<AetherBaseMob, Alert> alerts = new HashMap<>();
    private final Map<UUID, Ignored> ignored = new HashMap<>();
    private final Map<UUID, Integer> seen = new HashMap<>();
    private final Tactician tactician = new Tactician(this);
    private final Map<UUID, Ignored> triedSpots = new HashMap<>();
    private int huntUntil;
    private int lastContact;
    private int lastTick;
    private int nextUpdate;

    /** @param anchored whether the squad decides how far its members go from their home */
    public Squad(boolean anchored) {
        this.anchored = anchored;
    }

    /** The squad of all mobs that belong to the same run of an event. */
    public static Squad ofEvent(UUID run) {
        events.values().removeIf(squad -> squad.members.isEmpty());
        return events.computeIfAbsent(run, ignored -> new Squad(false));
    }

    /** Lets a mob that belongs to nobody fight together with those of its kind around it. */
    public static void gather(AetherBaseMob mob) {
        if (mob.getSquad() != null || !mob.usesTactics() || mob.getEventRunId() != null || mob.hasDefaultEventHome()) return;
        List<AetherBaseMob> around = mob.level().getEntitiesOfClass(AetherBaseMob.class, mob.getBoundingBox().inflate(LOOSE_RANGE, LOOSE_HEIGHT, LOOSE_RANGE),
                other -> other != mob && belongTogether(mob, other));
        for (AetherBaseMob other : around) {
            Squad squad = other.getSquad();
            if (squad != null && squad.loose && squad.members.size() < LOOSE_SIZE) {
                squad.add(mob);
                return;
            }
        }
        Squad squad = new Squad(true);
        squad.loose = true;
        squad.lastContact = MinecraftServer.currentTick;
        squad.add(mob);
        for (AetherBaseMob other : around) {
            if (squad.members.size() >= LOOSE_SIZE) break;
            if (other.getSquad() == null && other.getTarget() == null && other.looksForEnemies()) squad.add(other);
        }
    }

    private static boolean belongTogether(AetherBaseMob mob, AetherBaseMob other) {
        boolean sameKind = mob.getCombatFactionId() == null ? other.getData() == mob.getData() : mob.getCombatFactionId().equals(other.getCombatFactionId());
        return sameKind && other.isAlive() && other.usesTactics() && other.getEventRunId() == null && !other.hasDefaultEventHome()
                && QxlInstanceScope.canInteract(mob, other);
    }

    private boolean isOver(int now) {
        return loose && now - lastContact > LOOSE_TICKS && ignored.isEmpty() && returning.isEmpty() && alerts.isEmpty()
                && members.stream().allMatch(member -> member.getTarget() == null);
    }

    public void add(AetherBaseMob mob) {
        if (mob.getSquad() != null) mob.getSquad().remove(mob);
        members.add(mob);
        mob.setSquad(this);
    }

    public void remove(AetherBaseMob mob) {
        members.remove(mob);
        returning.remove(mob);
        alerts.remove(mob);
        mob.getTactics().setOrder(null);
    }

    public Set<AetherBaseMob> members() {
        return members;
    }

    /** Everybody of its squad within that many blocks, also the mob itself. Nobody if it has no squad. */
    public static List<AetherBaseMob> around(AetherBaseMob mob, double range) {
        Squad squad = mob.getSquad();
        return squad == null ? List.of() : squad.members.stream().filter(member -> member.isAlive() && member.distanceTo(mob) <= range).toList();
    }

    public static void enrageAround(AetherBaseMob mob, double range, int ticks) {
        for (AetherBaseMob member : around(mob, range)) member.getTactics().enrage(ticks);
    }

    public boolean isAnchored() {
        return anchored;
    }

    public boolean isReturning(AetherBaseMob mob) {
        return returning.containsKey(mob);
    }

    public int ticksSinceContact() {
        return MinecraftServer.currentTick - lastContact;
    }

    public Tactician tactician() {
        return tactician;
    }

    private boolean isHunting() {
        return MinecraftServer.currentTick < huntUntil;
    }

    /** Everybody goes after somebody who may be far away from their home. */
    public void hunt(AetherBaseMob caller, LivingEntity target) {
        huntUntil = MinecraftServer.currentTick + HUNT_TICKS;
        lastContact = MinecraftServer.currentTick;
        returning.clear();
        seen.put(target.getUUID(), MinecraftServer.currentTick + HUNT_TICKS / 2);
        alert(caller, target);
        caller.setTarget(target, EntityTargetEvent.TargetReason.TARGET_ATTACKED_NEARBY_ENTITY);
    }

    public static int chaseRange(AetherBaseMob mob) {
        if (mob.getSquad() != null && mob.getSquad().isHunting()) return HUNT_CHASE;
        Integer own = mob.getData().getChaseDistance();
        return own != null ? own : Math.max(MIN_CHASE, mob.getHomeRadius() + CHASE_BUFFER);
    }

    public static int maxChaseRange(AetherBaseMob mob) {
        return chaseRange(mob) + EXTRA_CHASE;
    }

    /** Whether the mob may turn against somebody, who either attacked the squad or was only seen. */
    public boolean mayFight(AetherBaseMob mob, LivingEntity target, boolean provoked) {
        if (!anchored) return true;
        if (isReturning(mob)) return false;
        double distance = distanceToHome(mob, target.position());
        if (provoked || target == mob.getTarget()) return distance <= maxChaseRange(mob);
        Ignored place = ignored.get(target.getUUID());
        if (place != null && MinecraftServer.currentTick < place.until()
                && place.position().distanceToSqr(target.position()) <= IGNORE_RADIUS * IGNORE_RADIUS) {
            return false;
        }
        return distance <= chaseRange(mob) + (mob.getTactics().isRanged() ? RANGED_SIGHT : 0);
    }

    public boolean hasSeenRecently(LivingEntity target) {
        Integer tick = seen.get(target.getUUID());
        return tick != null && MinecraftServer.currentTick - tick <= RECENTLY_SEEN_TICKS;
    }

    /** Whether one of the archers has a clear shot. */
    public boolean hasShooterAt(LivingEntity target) {
        for (AetherBaseMob member : members) {
            if (member.isAlive() && member.getTarget() == target && member.getTactics().isRanged()
                    && member.getSensing().hasLineOfSight(target)) return true;
        }
        return false;
    }

    /** Called once a member has turned against somebody. */
    public void onTarget(AetherBaseMob mob, LivingEntity target) {
        if (members.stream().noneMatch(member -> member != mob && member.getTarget() != null)) lastContact = MinecraftServer.currentTick;
        seen.put(target.getUUID(), MinecraftServer.currentTick);
        alert(mob, target);
    }

    public void onHurt(AetherBaseMob mob, LivingEntity attacker) {
        if (isReturning(mob)) {
            if (distanceToHome(mob, mob.position()) > chaseRange(mob)
                    || distanceToHome(mob, attacker.position()) > maxChaseRange(mob)) return;
            returning.clear();
        }
        lastContact = MinecraftServer.currentTick;
        ignored.remove(attacker.getUUID());
        tactician.onHurt(mob, attacker);
        if (mob.isValidCombatTarget(attacker)) {
            seen.put(attacker.getUUID(), MinecraftServer.currentTick);
            alert(mob, attacker);
        }
    }

    private void alert(AetherBaseMob source, LivingEntity target) {
        for (AetherBaseMob member : members) {
            if (member == source || member.getTarget() != null || alerts.containsKey(member) || isReturning(member)
                    || !Objects.equals(member.getCombatFactionId(), source.getCombatFactionId())
                    || member.level() != source.level() || member.distanceToSqr(source) > ALERT_RANGE * ALERT_RANGE) continue;
            int delay = member.getRandom().nextIntBetweenInclusive(MIN_ALERT_DELAY, MAX_ALERT_DELAY);
            alerts.put(member, new Alert(target, MinecraftServer.currentTick + delay));
        }
    }

    /** Every member calls this each tick, the first one does the work. */
    public void tick() {
        int now = MinecraftServer.currentTick;
        if (lastTick == now) return;
        lastTick = now;
        if (!alerts.isEmpty()) answerAlerts(now);
        if (now < nextUpdate) return;
        nextUpdate = now + UPDATE_TICKS;
        members.removeIf(member -> member.isRemoved() || !member.isAlive());
        returning.keySet().retainAll(members);
        alerts.keySet().retainAll(members);
        ignored.replaceAll((id, place) -> place.isStillThere() ? new Ignored(place.target(), place.position(), now + IGNORE_TICKS) : place);
        ignored.values().removeIf(place -> now >= place.until());
        triedSpots.values().removeIf(place -> now >= place.until());
        seen.values().removeIf(tick -> now - tick > UNSEEN_TICKS);
        if (anchored) update(now);
        if (isOver(now)) {
            for (AetherBaseMob member : List.copyOf(members)) {
                remove(member);
                member.setSquad(null);
            }
            return;
        }
        tactician.update(now);
    }

    private void answerAlerts(int now) {
        for (var entry : List.copyOf(alerts.entrySet())) {
            if (now < entry.getValue().at()) continue;
            AetherBaseMob mob = entry.getKey();
            LivingEntity target = entry.getValue().target();
            alerts.remove(mob);
            if (mob.isAlive() && !mob.isRemoved() && mob.getTarget() == null && target.level() == mob.level() && mob.looksForEnemies()) {
                mob.setTarget(target, EntityTargetEvent.TargetReason.TARGET_ATTACKED_NEARBY_ENTITY);
            }
        }
    }

    private void update(int now) {
        returning.entrySet().removeIf(entry -> {
            AetherBaseMob mob = entry.getKey();
            return mob.isHomeLit() || now - entry.getValue() > RETURN_TIMEOUT
                    || distanceToHome(mob, mob.position()) <= Math.max(4, mob.getHomeRadius());
        });

        for (AetherBaseMob member : List.copyOf(members)) {
            LivingEntity target = member.getTarget();
            if (target == null) continue;
            if (member.getSensing().hasLineOfSight(target)) seen.put(target.getUUID(), now);
            if (target.getLastHurtByMob() instanceof AetherBaseMob attacker && members.contains(attacker)) {
                lastContact = Math.max(lastContact, now - Math.max(0, target.tickCount - target.getLastHurtByMobTimestamp()));
            }
        }

        List<AetherBaseMob> fighting = members.stream().filter(member -> member.getTarget() != null).toList();
        for (AetherBaseMob member : fighting) {
            LivingEntity target = member.getTarget();
            if (!target.isAlive() || target.isRemoved() || target.level() != member.level() || target.isSpectator()
                    || !seen.containsKey(target.getUUID())
                    || member.distanceTo(target) > (isHunting() ? HUNT_CHASE + EXTRA_CHASE : MAX_TARGET_DISTANCE)) {
                member.setCombatTarget(null, EntityTargetEvent.TargetReason.FORGOT_TARGET);
            }
        }

        fighting = members.stream().filter(member -> member.getTarget() != null).toList();
        if (fighting.isEmpty()) {
            for (AetherBaseMob member : members) {
                if (member.getHealth() < member.getMaxHealth() && !tactician.isRunning(member)) {
                    member.setHealth(Math.min(member.getMaxHealth(), member.getHealth() + member.getMaxHealth() * HEAL_PER_UPDATE));
                    // Nothing is left of what they did to it, so they have no share in its loot either
                    if (member.getHealth() >= member.getMaxHealth()) member.forgetDamage();
                }
                if (!tactician.isRunning(member) && distanceToHome(member, member.position()) > member.getHomeRadius() + CHASE_BUFFER) sendHome(member, now);
            }
            return;
        }

        List<AetherBaseMob> givingUp = fighting.stream().filter(member -> givesUp(member, now)).toList();
        for (AetherBaseMob member : givingUp) {
            if (member.getTactics().isOutOfReach()) {
                Ignored spot = new Ignored(member.getTarget(), member.getTarget().position(), now + IGNORE_TICKS);
                ignored.put(member.getTarget().getUUID(), spot);
                triedSpots.put(member.getTarget().getUUID(), new Ignored(spot.target(), spot.position(), now + REMEMBER_SPOT_TICKS));
            }
        }
        // The last ones to give up take everybody else with them
        for (AetherBaseMob member : givingUp.size() == fighting.size() ? List.copyOf(members) : givingUp) {
            if (!tactician.isRunning(member)) sendHome(member, now);
        }
        if (givingUp.size() == fighting.size()) {
            alerts.clear();
            return;
        }

        // Someone who lost sight or found no room at first joins the others again
        AetherBaseMob caller = fighting.stream().filter(member -> !givingUp.contains(member)).findFirst().orElseThrow();
        if (hasSeenRecently(caller.getTarget())) alert(caller, caller.getTarget());
    }

    private boolean givesUp(AetherBaseMob mob, int now) {
        if (tactician.isRunning(mob)) return false;
        if (mob.getTactics().isOutOfReach()) {
            // The same ledge does not fool them for as long as the first time
            Ignored tried = triedSpots.get(mob.getTarget().getUUID());
            if (now - lastContact > (tried != null && tried.isStillThere() ? KNOWN_SPOT_TICKS : HOPELESS_TICKS)) return true;
        }
        if (!mob.hasHome()) return false;
        double distance = distanceToHome(mob, mob.position());
        return distance > maxChaseRange(mob) || distance > chaseRange(mob) && now - lastContact > CONTACT_TICKS;
    }

    private void sendHome(AetherBaseMob mob, int now) {
        if (mob.getTarget() != null) mob.setCombatTarget(null, EntityTargetEvent.TargetReason.FORGOT_TARGET);
        if (mob.hasHome() && !mob.isHomeLit() && distanceToHome(mob, mob.position()) > Math.max(4, mob.getHomeRadius())) returning.putIfAbsent(mob, now);
    }

    public static double distanceToHome(AetherBaseMob mob, Vec3 position) {
        return mob.hasHome() ? Math.sqrt(Vec3.atBottomCenterOf(mob.getHomePosition()).distanceToSqr(position)) : 0;
    }
}
