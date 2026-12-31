package de.erethon.aether.ai.tactics;

import de.erethon.aether.Aether;
import de.erethon.aether.ai.tactics.Order.Duty;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.spellbook.effects.StunEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.event.entity.EntityTargetEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Decides who of a squad attacks, who waits for an opening, and when they try something together. */
public final class Tactician {

    static final int PLAN_LEVEL = 6;
    static final int ADAPT_LEVEL = 11;

    private static final double CIRCLE_RADIUS = 4.5;
    private static final double CIRCLE_SPEED = 0.9;
    private static final double DRIFT = 0.12;
    /** Until they are this close, everybody comes closer. */
    private static final double APPROACH_DISTANCE = 9;
    private static final double APPROACH_SPREAD = Math.toRadians(55);
    private static final double SWAP_CHANCE = 0.35;
    private static final int REST_TICKS = 70;

    private static final int BUSY_TICKS = 8;
    private static final double RUNNING_SPEED = 0.16;
    private static final int LEAD_TICKS = 25;
    private static final double RANGED_DISTANCE = 8;
    private static final int RANGED_HITS = 3;
    private static final int RANGED_MEMORY = 200;
    private static final double ARCHER_DANGER = 5;
    private static final double LONELY_DISTANCE = 10;

    /** Seldom, so that a fight stays readable. */
    private static final int SHOUT_PAUSE = 20 * 12;
    private static final int SHOT_SPACING = 14;
    private static final int FIRST_PLAN_TICKS = 80;
    private static final int PLAN_PAUSE = 160;
    private static final int BROKEN_PAUSE = 240;
    private static final int BROKEN_FALTER = 35;

    private static final int FALTER_TICKS = 60;
    private static final int FURY_TICKS = 160;
    private static final int SCATTER_TICKS = 70;
    private static final double SCATTER_DISTANCE = 14;
    private static final double HELP_HEALTH = 0.5;
    private static final double HELP_DISTANCE = 128;
    private static final int HELP_TIMEOUT = 20 * 25;
    private static final double HELP_ARRIVED = 10;
    private static final double RUN_SPEED = 1.3;

    /** What the squad has seen somebody do in this fight. */
    private static final class Opponent {
        private Vec3 position;
        private Vec3 movement = Vec3.ZERO;
        private int rangedHits;
        private int lastRangedHit;

        private boolean shoots(int now) {
            return rangedHits >= RANGED_HITS && now - lastRangedHit < RANGED_MEMORY;
        }
    }

    private record Run(AetherBaseMob mob, Squad help, LivingEntity from, int until) {
    }

    private final Squad squad;
    private final Map<UUID, Opponent> opponents = new HashMap<>();
    private final Map<AetherBaseMob, Integer> resting = new HashMap<>();
    private final Map<AetherBaseMob, Integer> faltering = new HashMap<>();
    private final Map<AetherBaseMob, Integer> scattering = new HashMap<>();

    private AetherBaseMob leader;
    private int nextShout;
    private Technique technique;
    private int nextTechnique;
    private double drift;
    private double driftStep = DRIFT;

    private boolean fighting;
    private int startSize;
    private boolean regrouped;
    private boolean calledHelp;
    private Run run;
    private SquadPlan plan;
    private Class<? extends SquadPlan> lastPlan;
    private int nextPlan;
    private int nextReassign;

    private AetherBaseMob lastShooter;
    private int lastShot;
    private boolean holdFire;

    Tactician(Squad squad) {
        this.squad = squad;
    }

    // What others tell it

    public void setLeader(@Nullable AetherBaseMob leader) {
        this.leader = leader;
    }

    public @Nullable AetherBaseMob leader() {
        return leader;
    }

    public void setTechnique(@Nullable Technique technique) {
        this.technique = technique;
    }

    public @Nullable Technique technique() {
        return technique;
    }

    /** One special attack at a time, with a pause in between. */
    boolean mayUseTechnique() {
        return MinecraftServer.currentTick >= nextTechnique && !holdFire;
    }

    void usedTechnique() {
        if (technique != null) nextTechnique = MinecraftServer.currentTick + technique.pause();
    }

    /** Archers take turns, unless they wait for a volley. */
    boolean mayShoot(AetherBaseMob mob) {
        return !holdFire && (plan instanceof SquadPlan.Volley volley && volley.isFiring() || lastShooter == mob || lastShooter == null
                || !lastShooter.isAlive() || MinecraftServer.currentTick - lastShot >= SHOT_SPACING);
    }

    void hasShot(AetherBaseMob mob) {
        lastShooter = mob;
        lastShot = MinecraftServer.currentTick;
    }

    void setHoldFire(boolean holdFire) {
        this.holdFire = holdFire;
    }

    /** Somebody who has just struck sometimes makes room for another one. */
    void onStrike(AetherBaseMob mob) {
        if (style() != FightingStyle.MINDLESS && mob.getRandom().nextDouble() < SWAP_CHANCE) resting.put(mob, MinecraftServer.currentTick + REST_TICKS);
    }

    void onHurt(AetherBaseMob mob, LivingEntity attacker) {
        int now = MinecraftServer.currentTick;
        if (technique == Technique.FRENZY && mob.getHealth() < mob.getMaxHealth() * 0.5) mob.getTactics().enrage(FURY_TICKS);
        if (mob.distanceTo(attacker) > RANGED_DISTANCE) {
            Opponent opponent = opponents.computeIfAbsent(attacker.getUUID(), id -> new Opponent());
            if (now - opponent.lastRangedHit > RANGED_MEMORY) opponent.rangedHits = 0;
            opponent.rangedHits++;
            opponent.lastRangedHit = now;
        }
        if (plan != null) plan.onHurt(mob, attacker);
    }

    /** The net hit, so everybody makes use of it. */
    void onSnared(LivingEntity target) {
        lastShot = 0;
        for (AetherBaseMob member : squad.members()) {
            if (member.getTarget() == target && !member.getTactics().isRanged()) member.getTactics().rushFor(40);
        }
    }

    void falter(AetherBaseMob mob, int ticks) {
        faltering.put(mob, MinecraftServer.currentTick + ticks);
    }

    /** Whether the mob is on its way to another camp. */
    boolean isRunning(AetherBaseMob mob) {
        return run != null && run.mob() == mob;
    }

    public String describePlan() {
        return plan == null ? "no plan" : plan.describe();
    }

    // Facts

    public FightingStyle style() {
        Map<FightingStyle, Integer> votes = new EnumMap<>(FightingStyle.class);
        for (AetherBaseMob member : squad.members()) votes.merge(FightingStyle.of(member), 1, Integer::sum);
        return votes.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(FightingStyle.RAIDER);
    }

    int level() {
        return squad.members().stream().mapToInt(AetherBaseMob::getMobLevel).max().orElse(1);
    }

    public static boolean isStunned(AetherBaseMob mob) {
        return mob.getBukkitLivingEntity().getEffects().stream().anyMatch(StunEffect.class::isInstance);
    }

    /** Whether somebody eats, drinks or channels a spell for everyone to see. */
    private static boolean isBusy(LivingEntity target) {
        if (!(target instanceof Player player)) return false;
        if (player.isUsingItem() && player.getTicksUsingItem() >= BUSY_TICKS) {
            ItemUseAnimation animation = player.getUseItem().getUseAnimation();
            if (animation == ItemUseAnimation.EAT || animation == ItemUseAnimation.DRINK) return true;
        }
        return ((org.bukkit.entity.LivingEntity) player.getBukkitEntity()).isChanneling();
    }

    // Decisions, twice a second

    void update(int now) {
        if (run != null && !continueRun(now)) run = null;
        resting.values().removeIf(until -> now >= until);
        faltering.values().removeIf(until -> now >= until);
        scattering.values().removeIf(until -> now >= until);
        List<AetherBaseMob> fighters = squad.members().stream().filter(mob -> mob.isAlive() && mob.usesTactics() && !squad.isReturning(mob)
                && !isRunning(mob)).toList();
        if (leader != null && !leader.isAlive()) {
            leader = null;
            if (fighting) onLeaderDeath(fighters);
        }
        fighters = fighters.stream().filter(mob -> mob.getTarget() != null).toList();
        if (fighters.isEmpty()) {
            if (fighting) forget();
            return;
        }
        if (!fighting) {
            fighting = true;
            nextPlan = now + FIRST_PLAN_TICKS;
        }
        startSize = Math.max(startSize, fighters.size());
        observe(fighters);
        drift += driftStep;
        if (fighters.getFirst().getRandom().nextInt(16) == 0) driftStep = -driftStep;
        if (now >= nextReassign) {
            nextReassign = now + 40;
            pressureLonely(fighters);
        }
        if (runForHelp(fighters, now)) return;

        Map<AetherBaseMob, Order> orders = new HashMap<>();
        Map<LivingEntity, List<AetherBaseMob>> groups = new LinkedHashMap<>();
        for (AetherBaseMob mob : fighters) groups.computeIfAbsent(mob.getTarget(), target -> new ArrayList<>()).add(mob);
        groups.forEach((target, group) -> assignRoles(target, group, orders, now));

        if (plan != null) {
            continuePlan(orders, now);
        } else if (now >= nextPlan && level() >= PLAN_LEVEL) {
            nextPlan = now + 40;
            groups.entrySet().stream().filter(entry -> entry.getKey() instanceof Player).max(Comparator.comparingInt(entry -> entry.getValue().size()))
                    .ifPresent(entry -> begin(SquadPlan.choose(this, entry.getKey(), entry.getValue(), lastPlan)));
        }

        for (AetherBaseMob mob : fighters) {
            Order order = orders.get(mob);
            if (faltering.containsKey(mob)) {
                order = Order.FALTER;
            } else if (scattering.containsKey(mob)) {
                order = new Order(Duty.FLEE, awayFrom(mob, mob.getTarget(), SCATTER_DISTANCE), RUN_SPEED, true);
            }
            mob.getTactics().setOrder(order);
        }
    }

    private void forget() {
        fighting = false;
        startSize = 0;
        regrouped = false;
        plan = null;
        lastPlan = null;
        holdFire = false;
        opponents.clear();
        resting.clear();
        faltering.clear();
        scattering.clear();
        for (AetherBaseMob member : squad.members()) {
            if (!isRunning(member)) member.getTactics().setOrder(null);
        }
    }

    private void observe(List<AetherBaseMob> fighters) {
        for (LivingEntity target : fighters.stream().map(AetherBaseMob::getTarget).distinct().toList()) {
            Opponent opponent = opponents.computeIfAbsent(target.getUUID(), id -> new Opponent());
            if (opponent.position != null) {
                Vec3 moved = target.position().subtract(opponent.position).multiply(1, 0, 1).scale(1.0 / Squad.UPDATE_TICKS);
                opponent.movement = moved.length() > 2 ? Vec3.ZERO : moved;
            }
            opponent.position = target.position();
        }
    }

    // Roles

    private void assignRoles(LivingEntity target, List<AetherBaseMob> group, Map<AetherBaseMob, Order> orders, int now) {
        FightingStyle style = style();
        Opponent opponent = opponents.get(target.getUUID());
        List<AetherBaseMob> archers = group.stream().filter(mob -> mob.getTactics().isRanged()).toList();
        List<AetherBaseMob> melee = new ArrayList<>(group.stream().filter(mob -> !mob.getTactics().isRanged() && !mob.getTactics().isOutOfReach()).toList());
        boolean zigzag = opponent.shoots(now) && style != FightingStyle.MINDLESS && level() >= PLAN_LEVEL;
        melee.forEach(mob -> mob.getTactics().setZigzag(zigzag));
        if (style == FightingStyle.MINDLESS || melee.isEmpty()) return;

        Comparator<AetherBaseMob> byNeed = Comparator.comparingDouble(mob -> mob.distanceTo(target)
                - (mob.getTactics().order() != null && mob.getTactics().order().attacks() ? 3 : 0) + (resting.containsKey(mob) ? 6 : 0));
        melee.sort(byNeed);
        int slots = style.attackers();
        List<AetherBaseMob> attackers = new ArrayList<>();
        List<AetherBaseMob> waiting = new ArrayList<>();
        for (AetherBaseMob mob : melee) {
            boolean far = mob.distanceTo(target) > APPROACH_DISTANCE;
            if (attackers.size() < slots || far) {
                attackers.add(mob);
            } else {
                waiting.add(mob);
            }
            orders.put(mob, Order.ATTACK);
        }

        boolean archerInDanger = archers.stream().anyMatch(archer -> archer.distanceTo(target) < ARCHER_DANGER);
        if (isBusy(target) || archerInDanger) {
            AetherBaseMob nearest = melee.stream().min(Comparator.comparingDouble(mob -> mob.distanceTo(target))).orElseThrow();
            waiting.remove(nearest);
            if (!attackers.contains(nearest)) attackers.add(nearest);
            orders.put(nearest, Order.RUSH);
        }
        for (int i = 0; i < attackers.size(); i++) {
            // The first one comes straight, the next ones from the sides
            attackers.get(i).getTactics().setApproach(i == 0 ? 0 : (i % 2 == 1 ? 1 : -1) * APPROACH_SPREAD);
        }

        if (!waiting.isEmpty() && opponent.movement.length() > RUNNING_SPEED) {
            Vec3 ahead = target.position().add(opponent.movement.scale(LEAD_TICKS));
            AetherBaseMob cutter = waiting.stream().min(Comparator.comparingDouble(mob -> mob.position().distanceToSqr(ahead))).orElseThrow();
            Vec3 place = TerrainSearch.standingPlace(cutter, ahead.x, ahead.y, ahead.z);
            if (place != null && cutter.mayGoTo(place)) {
                waiting.remove(cutter);
                orders.put(cutter, new Order(Duty.INTERCEPT, place, RUN_SPEED, false));
            }
        }
        circle(target, attackers.getFirst(), waiting, orders);
    }

    private void circle(LivingEntity target, AetherBaseMob front, List<AetherBaseMob> waiting, Map<AetherBaseMob, Order> orders) {
        double start = angle(target, front);
        waiting.sort(Comparator.comparingDouble(mob -> relative(angle(target, mob) - start)));
        for (int i = 0; i < waiting.size(); i++) {
            AetherBaseMob mob = waiting.get(i);
            double angle = start + Math.PI * 2 * (i + 1) / (waiting.size() + 1) + Math.sin(drift) * 0.5;
            for (double radius : new double[]{CIRCLE_RADIUS, CIRCLE_RADIUS - 1.5}) {
                Vec3 place = TerrainSearch.standingPlace(mob, target.getX() + Math.cos(angle) * radius, target.getY(), target.getZ() + Math.sin(angle) * radius);
                if (place == null || !mob.mayGoTo(place) || !TerrainSearch.isClear(mob, place.add(0, mob.getEyeHeight(), 0), target.getEyePosition())) continue;
                orders.put(mob, new Order(Duty.CIRCLE, place, CIRCLE_SPEED, false));
                break;
            }
        }
    }

    static double angle(LivingEntity center, LivingEntity other) {
        return Math.atan2(other.getZ() - center.getZ(), other.getX() - center.getX());
    }

    private static double relative(double angle) {
        double full = Math.PI * 2;
        return (angle % full + full) % full;
    }

    static @Nullable Vec3 awayFrom(AetherBaseMob mob, LivingEntity target, double distance) {
        double angle = angle(target, mob);
        for (double turn : new double[]{0, 0.6, -0.6, 1.2, -1.2}) {
            Vec3 place = TerrainSearch.standingPlace(mob, target.getX() + Math.cos(angle + turn) * distance, mob.getY(), target.getZ() + Math.sin(angle + turn) * distance);
            if (place != null && mob.mayGoTo(place)) return place;
        }
        return null;
    }

    /** Somebody of a group who stands alone gets more attention. */
    private void pressureLonely(List<AetherBaseMob> fighters) {
        if (style() == FightingStyle.MINDLESS || level() < PLAN_LEVEL) return;
        Map<LivingEntity, Long> attackers = new HashMap<>();
        fighters.forEach(mob -> attackers.merge(mob.getTarget(), 1L, Long::sum));
        if (attackers.size() < 2) return;
        LivingEntity lonely = attackers.keySet().stream().filter(target -> target instanceof Player && attackers.keySet().stream()
                .allMatch(other -> other == target || other.distanceTo(target) > LONELY_DISTANCE)).min(Comparator.comparingLong(attackers::get)).orElse(null);
        if (lonely == null) return;
        fighters.stream().filter(mob -> mob.getTarget() != lonely && attackers.get(mob.getTarget()) > attackers.get(lonely)
                        && mob.getTactics().order() != null && !mob.getTactics().order().attacks() && mob.distanceTo(lonely) < 20)
                .min(Comparator.comparingDouble(mob -> mob.distanceTo(lonely)))
                .ifPresent(mob -> mob.setTarget(lonely, EntityTargetEvent.TargetReason.CLOSEST_PLAYER));
    }

    // Plans

    /** Starts a plan now, whatever the level. For testing. */
    public boolean force(String name) {
        LivingEntity target = squad.members().stream().map(AetherBaseMob::getTarget).filter(Objects::nonNull).findFirst().orElse(null);
        if (target == null) return false;
        plan = null;
        begin(SquadPlan.byName(name, this, target, squad.members().stream().filter(mob -> mob.getTarget() == target && mob.usesTactics()).toList()));
        return plan != null;
    }

    private void begin(@Nullable SquadPlan next) {
        if (next == null) return;
        plan = next;
        lastPlan = next.getClass();
        if (next instanceof SquadPlan.Regroup) regrouped = true;
        next.announce();
    }

    private void continuePlan(Map<AetherBaseMob, Order> orders, int now) {
        SquadPlan.State state = plan.update(orders, now);
        if (state == SquadPlan.State.RUNNING) return;
        holdFire = false;
        if (state == SquadPlan.State.BROKEN) {
            for (AetherBaseMob member : plan.members()) {
                if (!member.isAlive()) continue;
                falter(member, BROKEN_FALTER);
                Cues.sound(member, Sound.ENTITY_VILLAGER_NO, style().speaks() ? 0.6f : 0, 0.7f);
            }
        }
        nextPlan = now + (state == SquadPlan.State.BROKEN ? BROKEN_PAUSE : PLAN_PAUSE) + (int) (Math.random() * 120);
        plan = null;
    }

    int startSize() {
        return startSize;
    }

    boolean hasRegrouped() {
        return regrouped;
    }

    Squad squad() {
        return squad;
    }

    // Morale

    private void onLeaderDeath(List<AetherBaseMob> fighters) {
        FightingStyle style = style();
        int now = MinecraftServer.currentTick;
        if (style != FightingStyle.MINDLESS) plan = null;
        holdFire = false;
        nextPlan = now + BROKEN_PAUSE;
        for (AetherBaseMob mob : fighters) {
            switch (style) {
                case BEAST -> scattering.put(mob, now + SCATTER_TICKS);
                case RAIDER -> {
                    if (mob.getRandom().nextBoolean()) {
                        falter(mob, FALTER_TICKS);
                    } else {
                        mob.getTactics().enrage(FURY_TICKS);
                    }
                }
                case SOLDIER -> {
                    falter(mob, FALTER_TICKS / 3);
                    mob.getTactics().enrage(FURY_TICKS);
                }
                case MINDLESS -> {
                }
            }
        }
        if (style.speaks() && !fighters.isEmpty()) shout(fighters.getFirst(), "aether.shout." + style.id() + ".leader_dead");
    }

    /** The last raider may fetch the next camp. */
    private boolean runForHelp(List<AetherBaseMob> fighters, int now) {
        if (calledHelp || fighters.size() != 1 || startSize < 3 || style() != FightingStyle.RAIDER || level() < PLAN_LEVEL) return false;
        AetherBaseMob last = fighters.getFirst();
        if (last.getHealth() > last.getMaxHealth() * HELP_HEALTH) return false;
        calledHelp = true;
        var camps = Aether.getInstance().getMobCamps();
        Squad help = camps == null ? null : camps.helpFor(last, HELP_DISTANCE);
        if (help == null) return false;
        run = new Run(last, help, last.getTarget(), now + HELP_TIMEOUT);
        plan = null;
        shout(last, "aether.shout.raider.help");
        return continueRun(now);
    }

    private boolean continueRun(int now) {
        AetherBaseMob mob = run.mob();
        AetherBaseMob friend = run.help().members().stream().filter(AetherBaseMob::isAlive).findFirst().orElse(null);
        if (!mob.isAlive() || mob.isRemoved() || friend == null || now >= run.until()) {
            mob.getTactics().setOrder(null);
            return false;
        }
        if (mob.distanceTo(friend) > HELP_ARRIVED) {
            mob.getTactics().setOrder(new Order(Duty.FLEE, friend.position(), RUN_SPEED, true));
            return true;
        }
        LivingEntity from = run.from();
        Squad help = run.help();
        mob.getTactics().setOrder(null);
        if (friend.hasHome()) mob.setHomeTo(friend.getHomePosition(), friend.getHomeRadius());
        help.add(mob);
        if (from.isAlive() && !from.isRemoved() && from.level() == mob.level()) {
            shout(mob, "aether.shout.raider.help_arrived");
            help.hunt(mob, from);
        }
        return false;
    }

    /** Lets one of the squad say something, unless somebody just did. */
    void shout(AetherBaseMob mob, String key) {
        int now = Bukkit.getCurrentTick();
        if (now < nextShout) return;
        nextShout = now + SHOUT_PAUSE;
        Cues.shout(mob, key);
    }
}
