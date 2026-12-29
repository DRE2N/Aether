package de.erethon.aether.ai.tactics;

import de.erethon.aether.ai.tactics.Order.Duty;
import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Sound;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Something a squad does together. One of them announces it, and it falls apart if somebody stops that one.
 * Each plan has an opening that players can see coming and use.
 */
abstract sealed class SquadPlan {

    enum State { RUNNING, DONE, BROKEN }

    private static final int ANNOUNCE_TICKS = 25;
    private static final int RUSH_TICKS = 70;

    protected final Tactician tactician;
    protected final LivingEntity target;
    protected final AetherBaseMob caller;
    protected final List<AetherBaseMob> melee;
    protected final List<AetherBaseMob> archers;
    private final List<AetherBaseMob> members;
    protected final int startedAt = MinecraftServer.currentTick;
    private int rushUntil = -1;
    protected boolean broken;

    private SquadPlan(Tactician tactician, LivingEntity target, List<AetherBaseMob> group) {
        this.tactician = tactician;
        this.target = target;
        members = List.copyOf(group);
        archers = group.stream().filter(mob -> mob.getTactics().isRanged()).toList();
        melee = group.stream().filter(mob -> !mob.getTactics().isRanged() && !mob.getTactics().isOutOfReach()).toList();
        AetherBaseMob leader = tactician.leader();
        caller = leader != null && group.contains(leader) ? leader
                : group.stream().max(Comparator.comparingDouble(mob -> mob.distanceTo(target))).orElseThrow();
    }

    /** Whether the terrain and the members allow it. Also finds the places. */
    protected abstract boolean prepare();

    protected abstract State carryOut(Map<AetherBaseMob, Order> orders, int elapsed);

    protected void onHurt(AetherBaseMob mob, LivingEntity attacker) {
    }

    List<AetherBaseMob> members() {
        return members;
    }

    String describe() {
        return getClass().getSimpleName().toLowerCase(Locale.ROOT) + (isRushing() ? ", attacking" : "");
    }

    void announce() {
        FightingStyle style = tactician.style();
        caller.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        if (style.speaks()) {
            tactician.shout(caller, "aether.shout." + style.id() + "." + getClass().getSimpleName().toLowerCase(Locale.ROOT));
            Cues.sound(caller, Sound.ENTITY_PILLAGER_CELEBRATE, 1, 0.8f);
        } else {
            Cues.sound(caller, Sound.ENTITY_WOLF_GROWL, 1, 0.7f);
        }
    }

    State update(Map<AetherBaseMob, Order> orders, int now) {
        if (!caller.isAlive() || Tactician.isStunned(caller) || broken) return State.BROKEN;
        if (!target.isAlive() || target.isRemoved() || members.stream().noneMatch(mob -> mob.getTarget() == target)) return State.DONE;
        int elapsed = now - startedAt;
        if (elapsed < ANNOUNCE_TICKS) {
            orders.put(caller, new Order(Duty.HOLD_LINE, null, 1, false));
            return State.RUNNING;
        }
        if (rushUntil >= 0) {
            if (now >= rushUntil) return State.DONE;
            for (AetherBaseMob mob : melee) orders.put(mob, Order.RUSH);
            return State.RUNNING;
        }
        return carryOut(orders, elapsed - ANNOUNCE_TICKS);
    }

    protected final State rush() {
        rushUntil = MinecraftServer.currentTick + RUSH_TICKS;
        return State.RUNNING;
    }

    protected final boolean isRushing() {
        return rushUntil >= 0;
    }

    protected static boolean isAt(AetherBaseMob mob, Vec3 place) {
        return !mob.isAlive() || mob.position().distanceToSqr(place) < 2.5 * 2.5;
    }

    protected final Vec3 center(List<AetherBaseMob> mobs) {
        Vec3 sum = Vec3.ZERO;
        for (AetherBaseMob mob : mobs) sum = sum.add(mob.position());
        return sum.scale(1.0 / mobs.size());
    }

    // The choice

    static @Nullable SquadPlan byName(String name, Tactician tactician, LivingEntity target, List<AetherBaseMob> group) {
        if (group.isEmpty()) return null;
        SquadPlan plan = switch (name) {
            case "pincer" -> new Pincer(tactician, target, group);
            case "bait" -> new Bait(tactician, target, group);
            case "volley" -> new Volley(tactician, target, group);
            case "guard" -> new Guard(tactician, target, group);
            case "regroup" -> new Regroup(tactician, target, group);
            default -> null;
        };
        return plan != null && plan.prepare() ? plan : null;
    }

    static @Nullable SquadPlan choose(Tactician tactician, LivingEntity target, List<AetherBaseMob> group, @Nullable Class<? extends SquadPlan> last) {
        FightingStyle style = tactician.style();
        if (style == FightingStyle.MINDLESS || group.size() < 2) return null;
        double health = group.stream().mapToDouble(mob -> mob.getHealth() / mob.getMaxHealth()).average().orElse(1);
        if (!tactician.hasRegrouped() && group.size() * 2 <= tactician.startSize() && health < 0.6) {
            SquadPlan regroup = new Regroup(tactician, target, group);
            if (regroup.prepare()) return regroup;
        }
        Map<SquadPlan, Double> scores = new HashMap<>();
        scores.put(new Pincer(tactician, target, group), style == FightingStyle.SOLDIER ? 1.5 : 2.5);
        scores.put(new Bait(tactician, target, group), style == FightingStyle.SOLDIER ? 0.0 : 1.8);
        scores.put(new Volley(tactician, target, group), style == FightingStyle.BEAST ? 0.0 : 2.2);
        scores.put(new Guard(tactician, target, group), style == FightingStyle.SOLDIER ? 3.0 : 1.0);
        return scores.entrySet().stream().filter(entry -> entry.getValue() > 0)
                .sorted(Comparator.comparingDouble(entry -> -entry.getValue() * (0.5 + Math.random()) + (entry.getKey().getClass() == last ? 3 : 0)))
                .map(Map.Entry::getKey).filter(SquadPlan::prepare).findFirst().orElse(null);
    }

    /** Two go around to the sides, then all attack at once. Whoever hits one of the two on the way stops it. */
    static final class Pincer extends SquadPlan {
        private static final double RADIUS = 6;
        private static final double ANGLE = Math.toRadians(105);
        private static final int TIMEOUT = 90;
        private final Map<AetherBaseMob, Double> flanks = new HashMap<>();

        private Pincer(Tactician tactician, LivingEntity target, List<AetherBaseMob> group) {
            super(tactician, target, group);
        }

        @Override
        protected boolean prepare() {
            if (melee.size() < 3) return false;
            List<AetherBaseMob> free = new ArrayList<>(melee);
            free.remove(caller);
            double front = Math.atan2(center(melee).z - target.getZ(), center(melee).x - target.getX());
            for (int side : new int[]{1, -1}) {
                double angle = front + side * ANGLE;
                AetherBaseMob nearest = free.stream().min(Comparator.comparingDouble(mob -> mob.position().distanceToSqr(point(angle)))).orElse(null);
                if (nearest == null || place(nearest, angle) == null) return false;
                free.remove(nearest);
                flanks.put(nearest, angle);
            }
            return true;
        }

        private Vec3 point(double angle) {
            return target.position().add(Math.cos(angle) * RADIUS, 0, Math.sin(angle) * RADIUS);
        }

        private @Nullable Vec3 place(AetherBaseMob mob, double angle) {
            Vec3 point = point(angle);
            Vec3 place = TerrainSearch.standingPlace(mob, point.x, point.y, point.z);
            return place != null && mob.mayGoTo(place) ? place : null;
        }

        @Override
        protected State carryOut(Map<AetherBaseMob, Order> orders, int elapsed) {
            boolean ready = true;
            for (var flank : flanks.entrySet()) {
                Vec3 place = place(flank.getKey(), flank.getValue());
                if (place == null) continue;
                ready &= isAt(flank.getKey(), place);
                orders.put(flank.getKey(), new Order(Duty.FLANK, place, 1.2, true));
            }
            return ready || elapsed >= TIMEOUT ? rush() : State.RUNNING;
        }

        @Override
        protected void onHurt(AetherBaseMob mob, LivingEntity attacker) {
            if (!isRushing() && attacker == target && flanks.containsKey(mob) && mob.distanceTo(attacker) < 6) broken = true;
        }
    }

    /** One falls back to where the others hide. Nothing happens to those who do not follow. */
    static final class Bait extends SquadPlan {
        private static final double DISTANCE = 12;
        private static final int HIDE_TICKS = 50;
        private static final int TIMEOUT = 180;
        private final Map<AetherBaseMob, Vec3> hidden = new HashMap<>();
        private AetherBaseMob bait;
        private Vec3 end;

        private Bait(Tactician tactician, LivingEntity target, List<AetherBaseMob> group) {
            super(tactician, target, group);
        }

        @Override
        protected boolean prepare() {
            if (melee.size() < 3) return false;
            bait = melee.stream().min(Comparator.comparingDouble(mob -> mob.distanceTo(target))).orElseThrow();
            end = Tactician.awayFrom(bait, target, DISTANCE);
            if (end == null) return false;
            for (AetherBaseMob mob : melee) {
                if (mob == bait) continue;
                Vec3 place = TerrainSearch.best(mob, end, 2, 7, spot -> {
                    if (!mob.mayGoTo(spot) || TerrainSearch.isClear(mob, target.getEyePosition(), spot.add(0, mob.getEyeHeight(), 0))) return TerrainSearch.UNSUITABLE;
                    return -spot.distanceTo(end) - 0.3 * spot.distanceTo(mob.position());
                });
                if (place != null) hidden.put(mob, place);
            }
            return hidden.size() >= 2;
        }

        @Override
        protected State carryOut(Map<AetherBaseMob, Order> orders, int elapsed) {
            hidden.forEach((mob, place) -> orders.put(mob, new Order(Duty.AMBUSH, place, 1.3, true)));
            if (elapsed < HIDE_TICKS) {
                orders.put(bait, Order.ATTACK);
                return State.RUNNING;
            }
            orders.put(bait, new Order(Duty.BAIT, end, 1.05, true));
            boolean followed = target.position().distanceTo(end) < 6 || hidden.keySet().stream().anyMatch(mob -> mob.isAlive() && mob.distanceTo(target) < 4);
            return followed ? rush() : elapsed >= TIMEOUT ? State.DONE : State.RUNNING;
        }
    }

    /** The archers draw together, and the others charge right behind the arrows. */
    static final class Volley extends SquadPlan {
        private static final int DRAW_TICKS = 40;
        private static final int FIRE_TICKS = 12;
        private boolean firing;

        private Volley(Tactician tactician, LivingEntity target, List<AetherBaseMob> group) {
            super(tactician, target, group);
        }

        boolean isFiring() {
            return firing;
        }

        @Override
        protected boolean prepare() {
            int ready = (int) archers.stream().filter(mob -> mob.getSensing().hasLineOfSight(target)).count();
            return ready >= 2 || ready == 1 && melee.size() >= 2 && tactician.level() >= Tactician.ADAPT_LEVEL;
        }

        @Override
        protected State carryOut(Map<AetherBaseMob, Order> orders, int elapsed) {
            if (archers.stream().noneMatch(AetherBaseMob::isAlive)) return State.BROKEN;
            if (elapsed < DRAW_TICKS) {
                tactician.setHoldFire(true);
                for (AetherBaseMob mob : melee) orders.put(mob, new Order(Duty.CIRCLE, Tactician.awayFrom(mob, target, 6), 1.1, false));
                return State.RUNNING;
            }
            tactician.setHoldFire(false);
            firing = true;
            return elapsed < DRAW_TICKS + FIRE_TICKS ? State.RUNNING : rush();
        }
    }

    /** The others stand in front of the archers. Going around them works, and so does pulling them apart. */
    static final class Guard extends SquadPlan {
        private static final double AHEAD = 3.5;
        private static final double SPACING = 1.7;
        private static final double LEASH = 4;
        private static final int DURATION = 180;

        private Guard(Tactician tactician, LivingEntity target, List<AetherBaseMob> group) {
            super(tactician, target, group);
        }

        @Override
        protected boolean prepare() {
            return !archers.isEmpty() && melee.size() >= 2;
        }

        @Override
        protected State carryOut(Map<AetherBaseMob, Order> orders, int elapsed) {
            List<AetherBaseMob> alive = archers.stream().filter(AetherBaseMob::isAlive).toList();
            if (alive.isEmpty() || elapsed >= DURATION) return State.DONE;
            Vec3 behind = center(alive);
            Vec3 forward = target.position().subtract(behind).multiply(1, 0, 1);
            if (forward.length() < AHEAD) return State.DONE;
            forward = forward.normalize();
            Vec3 side = new Vec3(-forward.z, 0, forward.x);
            Vec3 middle = behind.add(forward.scale(AHEAD));
            for (int i = 0; i < melee.size(); i++) {
                AetherBaseMob mob = melee.get(i);
                Vec3 point = middle.add(side.scale((i - (melee.size() - 1) / 2.0) * SPACING));
                if (point.distanceTo(target.position()) < LEASH) {
                    orders.put(mob, Order.ATTACK);
                    continue;
                }
                Vec3 place = TerrainSearch.standingPlace(mob, point.x, point.y, point.z);
                if (place != null && mob.mayGoTo(place)) orders.put(mob, new Order(Duty.HOLD_LINE, place, 1.1, false));
            }
            return State.RUNNING;
        }
    }

    /** The survivors run to a better place and catch their breath there, unless somebody chases them. */
    static final class Regroup extends SquadPlan {
        private static final int TIMEOUT = 200;
        private static final float HEAL = 0.03f;
        private Vec3 place;

        private Regroup(Tactician tactician, LivingEntity target, List<AetherBaseMob> group) {
            super(tactician, target, group);
        }

        @Override
        protected boolean prepare() {
            Vec3 away = Tactician.awayFrom(caller, target, 14);
            if (away == null) return false;
            place = TerrainSearch.best(caller, away, 0, 6, spot -> {
                if (!caller.mayGoTo(spot) || spot.distanceTo(target.position()) < 9) return TerrainSearch.UNSUITABLE;
                return (TerrainSearch.isClear(caller, target.getEyePosition(), spot.add(0, caller.getEyeHeight(), 0)) ? 0 : 8) + spot.y - target.getY();
            });
            return place != null;
        }

        @Override
        protected State carryOut(Map<AetherBaseMob, Order> orders, int elapsed) {
            if (elapsed >= TIMEOUT || elapsed > 40 && target.position().distanceTo(place) < 5) return State.DONE;
            for (AetherBaseMob mob : members()) {
                orders.put(mob, new Order(Duty.REGROUP, place, 1.3, true));
                if (mob.isAlive() && isAt(mob, place)) mob.setHealth(Math.min(mob.getMaxHealth(), mob.getHealth() + mob.getMaxHealth() * HEAL));
            }
            return State.RUNNING;
        }
    }
}
