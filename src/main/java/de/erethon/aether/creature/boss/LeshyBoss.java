package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.aether.ai.LowClearanceNavigation;
import de.erethon.aether.combat.LeshySettings;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static de.erethon.aether.creature.boss.LeshyMoves.*;

/**
 * The Waldschrat, who guards an old forest. His roots hold players, his crows blind them, and he sinks into the ground
 * to come back behind a tree. Totems around the clearing heal him for as long as they are awake. Whoever fells a tree
 * during the fight has him after them.
 */
public class LeshyBoss extends ActionBoss {

    private static final Key CREAK = Key.key("aether", "leshy.creak");
    private static final Key STEPS = Key.key("entity.creaking.step");
    private static final Key CRACK = Key.key("aether", "leshy.crack");
    private static final Key AWAKE = Key.key("entity.creaking.activate");
    private static final Key ROOTS = Key.key("block.roots.break");
    private static final Key RUSTLE = Key.key("aether", "leshy.rustle");
    private static final Key IMPACT = Key.key("item.mace.smash_ground_heavy");
    private static final Key GROWL = Key.key("entity.wolf.growl");

    private static final String WOLF = "Waldschrat_Wolf";

    private static final double VITALITY = 2;
    private static final double POSTURE = 0.13;
    private static final double SIGHT = 30;
    /** How far from where the fight began he can get, in blocks. */
    private static final double LEASH = 22;
    private static final float WIDTH = 2.2f;
    private static final float HEIGHT = 7.1f;
    /** What can be hit. The antlers are higher. */
    private static final EntityDimensions BODY = EntityDimensions.scalable(WIDTH, HEIGHT);
    /** Only his legs and hips need room. With the rest he walks through the leaves, or he would be stuck below the first tree. */
    private static final double CLEARANCE = 2.9;
    /** He walks over roots and fallen trunks. */
    private static final double STEP_HEIGHT = 1.1;
    private static final int STEP_GAP = 14;

    private static final double DESPAIR_PAUSE = 0.7;
    /** In the end he uses his magic so much less often, and his claws instead. */
    private static final double DESPAIR_RARER = 1.5;

    private static final int ROOTS_PERIOD = 160;
    private static final int CROWS_PERIOD = 300;
    private static final int THORNS_PERIOD = 240;
    private static final int CALL_PERIOD = 900;
    private static final int BLINK_RETRY = 40;
    private static final double SLAM_CHANCE = 0.4;

    private static final double ROOTS_DAMAGE = 0.08;
    private static final double THORNS_DAMAGE = 0.25;
    private static final double THORNS_PUSH = 0.9;
    private static final double THORNS_STRAIN = 0.35;
    /** Share of his health that stops the call. */
    private static final double CALL_SHARE = 0.03 / VITALITY;

    private static final double ROT_RADIUS = 4;
    private static final int ROT_TICKS = 400;
    /** Twice a second. */
    private static final double ROT_DAMAGE = 0.04;

    private static final double WOLF_RADIUS = 13;
    /** Radians between two of them. */
    private static final double WOLF_GAP = 0.2;
    private static final int WOLF_LOOKS = 20;
    private static final double[] WOLF_CLOSER = {1, 0.85, 0.7};
    private static final double WOLF_CLIMB = 4;
    private static final double WOLF_WIDTH = 0.9;
    private static final double WOLF_TALL = 1.2;

    /** Whoever is teleported further than this many blocks has left his roots and crows behind. */
    private static final double ESCAPE = 4;

    private static final int FELLING_TICKS = 100;

    /** Animations during which he does nothing else. */
    private enum Scene { VANISH, RETURN, CALL, ROAR }

    /** Tells him who fells a tree in his forest. */
    final class Felling implements Listener {

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onBreak(BlockBreakEvent event) {
            if (Tag.LOGS.isTagged(event.getBlock().getType()) && isNear(event.getBlock().getLocation())) punish(event.getPlayer());
        }
    }

    /**
     * Frees whoever is suddenly somewhere else. His own tick would do so as well, but it stops when nobody is near him, and
     * roots do not end by themselves.
     */
    final class Leaving implements Listener {

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onTeleport(PlayerTeleportEvent event) {
            if (LeshyMoves.isFar(event.getFrom(), event.getTo(), ESCAPE)) free(event.getPlayer());
        }

        @EventHandler
        public void onWorldChange(PlayerChangedWorldEvent event) {
            free(event.getPlayer());
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            free(event.getPlayer());
        }

        @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
        public void onDeath(PlayerDeathEvent event) {
            free(event.getPlayer());
        }

        private void free(Player player) {
            snares.free(player);
            crows.free(player);
        }
    }

    private final LeshySettings settings;
    private final Blasts blasts = new Blasts();
    /** The rotten vines, which stay while he does something else. */
    private final Blasts rot = new Blasts();
    private final List<AetherBaseMob> wolves = new ArrayList<>();
    private @Nullable Totems totems;
    private @Nullable Snares snares;
    private @Nullable CrowSwarm crows;
    private @Nullable Felling felling;
    private @Nullable Leaving leaving;
    private List<Player> players = List.of();
    /** Whether the totems stand for this fight. */
    private boolean placed;

    private @Nullable Scene scene;
    private int sceneTick;
    /** The call or the roar, which comes as soon as his other magic is over. */
    private @Nullable Scene pending;
    /** Whether this call wakes a totem instead of bringing wolves. */
    private boolean wakes;
    /** Where he comes out of the ground. */
    private @Nullable Location exit;
    private @Nullable Player target;

    private int rootsIn;
    private int crowsIn;
    private int thornsIn;
    private int callIn;
    private int blinkIn;
    /** Tick of his life until which crows fly or disturb somebody. */
    private int crowsUntil;
    /** The move of which he has shown a frame last, and that frame. */
    private String doing = "";
    private int frame;
    /** Whoever the thorns of this move have already hit. */
    private final Set<UUID> pierced = new HashSet<>();

    private @Nullable Player feller;
    private int fellingLeft;
    /** Whether the next roots are meant for whoever felled a tree. */
    private boolean angry;

    protected LeshyBoss(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        settings = LeshySettings.of(null);
    }

    public LeshyBoss(NPCData data, World world) {
        this(data, world, null);
    }

    public LeshyBoss(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, LeshyMoves.form());
        settings = LeshySettings.of(data.getCfg());
        phaseThresholds = thresholds();
        postureShare = POSTURE / VITALITY;
        sight = SIGHT;
        resetTimes();
    }

    private void resetTimes() {
        rootsIn = ROOTS_PERIOD / 3;
        crowsIn = CROWS_PERIOD / 2;
        thornsIn = THORNS_PERIOD / 3;
        callIn = CALL_PERIOD;
        blinkIn = blinkTicks(settings.blinkSeconds(), 0);
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        setAttribute(Attribute.KNOCKBACK_RESISTANCE, 1);
        setAttribute(Attribute.STEP_HEIGHT, STEP_HEIGHT);
        totems = new Totems(this, settings);
        snares = new Snares(this, settings);
        crows = new CrowSwarm(this, settings);
        felling = new Felling();
        Bukkit.getPluginManager().registerEvents(felling, Aether.getInstance());
        leaving = new Leaving();
        Bukkit.getPluginManager().registerEvents(leaving, Aether.getInstance());
        sound(CREAK, 3, 0.8f);
    }

    private void setAttribute(Attribute attribute, double value) {
        AttributeInstance instance = getBukkitLivingEntity().getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    @Override
    protected int riseTicks() {
        return RISE_TICKS;
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return BODY;
    }

    @Override
    public double clearance() {
        return CLEARANCE * size();
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new LowClearanceNavigation(this, level);
    }

    @Override
    protected double vitality() {
        return VITALITY;
    }

    @Override
    public boolean owns(@NotNull org.bukkit.entity.Entity entity) {
        return totems != null && totems.contains(entity)
                || wolves.stream().anyMatch(wolf -> wolf.getUUID().equals(entity.getUniqueId()));
    }

    @Override
    public void tick() {
        super.tick();
        if (totems != null && !isDeadOrDying() && !isRemoved()) stayInForest();
    }

    /** Nothing lures him out of his clearing. */
    private void stayInForest() {
        Location home = home();
        double x = getX() - home.getX(), z = getZ() - home.getZ();
        double far = Math.hypot(x, z);
        if (far > LEASH) setPos(home.getX() + x * LEASH / far, getY(), home.getZ() + z * LEASH / far);
    }

    private boolean isNear(Location place) {
        Location home = home();
        return place.getWorld() == home.getWorld() && place.distanceSquared(home) <= sight * sight;
    }

    /** Whether somebody fights him or is at least close enough to. */
    boolean takesPart(Player player) {
        return players.contains(player) || isNear(player.getLocation());
    }

    @Override
    public boolean canBeControlledBy(@NotNull LivingEntity actor) {
        return totems == null || !(actor instanceof Player player) || takesPart(player);
    }

    /** Whoever shoots from outside the fight, where he cannot answer, does nothing to him. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        if (totems != null && source.getEntity() != null && source.getEntity().getBukkitEntity() instanceof Player player
                && !takesPart(player)) return false;
        return super.hurtServer(level, source, amount, type);
    }

    // -- The parts of the fight

    @Override
    protected void onPhaseStart(int phase) {
        super.onPhaseStart(phase);
        enter(phase);
    }

    private void enter(int phase) {
        pauseFactor = phase >= DESPAIR ? DESPAIR_PAUSE : 1;
        if (phase >= ESCALATION) pending = phase >= DESPAIR ? Scene.ROAR : Scene.CALL;
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        players = fighters;
        blasts.tick(fighters);
        rot.tick(fighters);
        // Whoever parries sends damage back at once, and that can have killed him. Then everything has been cleaned up already.
        if (isDeadOrDying()) return;
        snares.tick(fighters);
        crows.tick(fighters);
        totems.tick();
        tickWolves();
        // They come when he has risen. Before that his health does not depend on the number of players yet.
        if (!placed && !isInScene()) {
            placed = true;
            totems.place(home());
        }
        if (!isAttacking()) doing = "";
        if (fellingLeft > 0) fellingLeft--;
        // He may have to wait before he can answer a felled tree, but not for somebody who has left.
        if (angry && !fighters.contains(feller)) angry = false;
        if (scene != null) tickScene();
        else if (!isInScene() && !isBreakbarBroken()) tickTimes();
        regenerate();
        if (doing.isEmpty() && !isInScene() && tickCount % STEP_GAP == 0 && getDeltaMovement().horizontalDistanceSqr() > 0.001) sound(STEPS, 2, 0.6f);
        showOmen();
    }

    private void regenerate() {
        // Thorns on armor could have killed him in this very tick.
        if (isBreakbarBroken() || isDeadOrDying()) return;
        double health = LeshyMoves.heal(getHealth(), getMaxHealth(), getCurrentPhase(), regen(totems.awake(), settings.totemRegenPercentPerSecond()));
        if (health > getHealth()) setHealth((float) health);
    }

    private void tickTimes() {
        int phase = getCurrentPhase();
        rootsIn--;
        crowsIn--;
        blinkIn--;
        if (phase >= ESCALATION) thornsIn--;
        if (phase == ESCALATION && --callIn <= 0 && pending == null && canCall()) pending = Scene.CALL;
        if (phase >= DESPAIR && pending == null && rot.isEmpty()) breakOut();
        // Every totem is awake and all wolves are here.
        if (pending == Scene.CALL && !canCall()) pending = null;
        if (isAttacking()) return;
        if (pending != null) {
            if (isCalm()) begin(pending);
        } else if (blinkIn <= 0) vanish();
    }

    /** Whether nothing holds or blinds anybody and no area is about to strike, so that players have to deal with one thing at a time. */
    private boolean isCalm() {
        return blasts.isEmpty() && !snares.anyHeld() && tickCount >= crowsUntil;
    }

    // -- Scenes

    private void begin(Scene next) {
        scene = next;
        sceneTick = 0;
        // One tick more than the animation, so that he does not begin anything else in between.
        switch (next) {
            case VANISH -> {
                playScene("blink_out", BLINK_OUT_TICKS + 1, 3);
                leaves();
                sound(RUSTLE, 2, 1);
            }
            case RETURN -> playScene("blink_in", BLINK_IN_TICKS + 1, 0);
            case CALL -> {
                pending = null;
                callIn = CALL_PERIOD;
                wakes = isAnyAsleep();
                playStoppableScene("totem_call", CALL_TICKS + 1, 4, CALL_SHARE);
                sound(CREAK, 4, 0.8f);
            }
            case ROAR -> {
                pending = null;
                playScene("roar", ROAR_TICKS + 1, 4);
                sound(AWAKE, 4, 0.5f);
            }
        }
    }

    private void tickScene() {
        // The model shows frame 0 one tick after the animation has begun.
        int shown = sceneTick++;
        switch (scene) {
            case VANISH -> {
                if (sceneTick == BLINK_OUT_TICKS) comeBack();
            }
            case RETURN -> {
                if (sceneTick < BLINK_IN_TICKS) return;
                scene = null;
                if (target != null && players.contains(target)
                        && Cover.isLaneFree(getBukkitEntity().getLocation(), target.getLocation(), body(), ambush(size()))) begin("ambush", 3);
            }
            case CALL -> {
                if (shown == CALL_AT) answerCall();
                if (sceneTick >= CALL_TICKS) scene = null;
            }
            case ROAR -> {
                if (shown == ROT_AT - ROT_WARNING) {
                    rot.clear();
                    breakOut();
                }
                if (sceneTick >= ROAR_TICKS) scene = null;
            }
        }
    }

    /** He only vanishes if there is a place to come back to. */
    private void vanish() {
        target = players.get(ThreadLocalRandom.current().nextInt(players.size()));
        exit = Cover.find(getBukkitEntity().getLocation(), target.getLocation(), home(), LEASH, body(), ambush(size()));
        blinkIn = exit == null ? BLINK_RETRY : blinkTicks(settings.blinkSeconds(), getCurrentPhase());
        if (exit != null) begin(Scene.VANISH);
    }

    private Cover.Body body() {
        return new Cover.Body(WIDTH * size(), clearance(), STEP_HEIGHT);
    }

    /** What hides him would also stop his ambush, so he comes out right beside it if he can. */
    private void stepOutOfCover() {
        if (target == null || !players.contains(target)) return;
        Location start = Cover.dashStart(exit, getBukkitEntity().getLocation(), target.getLocation(), home(), LEASH, body(), ambush(size()));
        if (start != null) exit = start;
    }

    private void comeBack() {
        stepOutOfCover();
        sound(CRACK, 0.8f, 1);
        setDeltaMovement(0, 0, 0);
        resetFallDistance();
        setPos(exit.getX(), exit.getY(), exit.getZ());
        if (target != null && players.contains(target)) {
            chase(target);
            face(target);
        }
        leaves();
        sound(CRACK, 0.8f, 1.2f);
        begin(Scene.RETURN);
    }

    private void face(Player player) {
        float yaw = (float) Math.toDegrees(Math.atan2(getX() - player.getX(), player.getZ() - getZ()));
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    private void leaves() {
        Location middle = getBukkitEntity().getLocation().add(0, 2.5, 0);
        middle.getWorld().spawnParticle(Particle.BLOCK, middle, 160, 1.2, 2, 1.2, Material.SPRUCE_LEAVES.createBlockData());
        middle.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, middle, 30, 1, 1.8, 1, 0.01);
    }

    private boolean isAnyAsleep() {
        return totems.awake() < totems.places().size();
    }

    private boolean canCall() {
        return isAnyAsleep() || wolves.size() < settings.wolfCount();
    }

    private void answerCall() {
        sound(AWAKE, 4, 0.7f);
        if (!totems.wakeOne()) callWolves();
    }

    /** They come where no totem is, so that whoever fights them is not at the totems. */
    private void callWolves() {
        Location home = home();
        List<Double> angles = totems.places().stream().map(place -> Math.atan2(place.getZ() - home.getZ(), place.getX() - home.getX())).toList();
        double angle = angles.isEmpty() ? ThreadLocalRandom.current().nextDouble(2 * Math.PI) : awayFrom(angles);
        int missing = settings.wolfCount() - wolves.size();
        for (int i = 0; i < missing; i++) {
            double way = angle + (i - (missing - 1) / 2.0) * WOLF_GAP;
            Location place = wolfPlace(home, way);
            if (place == null) continue;
            AetherBaseMob wolf = helper(WOLF, AetherBaseMob.class, place, settings.wolf());
            if (wolf == null) return;
            wolves.add(wolf);
        }
        sound(GROWL, 3, 0.6f);
    }

    /** @return where a wolf has room, as close to that direction as possible, or null */
    private @Nullable Location wolfPlace(Location home, double angle) {
        // All of them together move on, so that no two of them get the same place.
        double step = WOLF_GAP * settings.wolfCount();
        for (double turn = 0; turn <= Math.PI / 2; turn += step) {
            for (int side = 1; side >= -1; side -= 2) {
                double way = angle + side * turn;
                for (double closer : WOLF_CLOSER) {
                    double away = WOLF_RADIUS * closer;
                    Location ground = Cover.ground(home.clone().add(Math.cos(way) * away, 0, Math.sin(way) * away), home.getY(), WOLF_CLIMB, WOLF_WIDTH);
                    if (ground != null && Cover.hasRoom(ground, WOLF_WIDTH, WOLF_TALL)) return ground;
                }
            }
        }
        return null;
    }

    private void tickWolves() {
        wolves.removeIf(wolf -> wolf.isRemoved() || wolf.isDeadOrDying());
        if (tickCount % WOLF_LOOKS != 0) return;
        for (AetherBaseMob wolf : wolves) {
            if (wolf.getTarget() != null && wolf.getTarget().isAlive()) continue;
            Player prey = players.get(ThreadLocalRandom.current().nextInt(players.size()));
            wolf.setTarget(((CraftPlayer) prey).getHandle(), EntityTargetEvent.TargetReason.CUSTOM);
        }
    }

    /** Rotten vines take the middle of the clearing away. */
    private void breakOut() {
        Blasts.Area area = Blasts.Area.circle(home(), ROT_RADIUS);
        rot.strike(getBukkitLivingEntity(), area, TelegraphStyle.NATURE, ROT_WARNING, TelegraphVolume.SPIKES, hit -> {
            play(area.place(), ROOTS, 3, 0.5f);
            rot.burn(getBukkitLivingEntity(), area, ROT_TICKS, inside -> inside.forEach(player -> enchant(player, ROT_DAMAGE)));
        });
    }

    // -- Moves

    @Override
    protected @Nullable String nextMove(double distance) {
        if (pending == null && isCalm()) {
            if (angry && canReach(feller, "roots")) return "roots";
            // Whatever has waited for the longest time.
            String due = null;
            int left = 1;
            if (rootsIn < left && players.stream().anyMatch(player -> canReach(player, "roots"))) {
                due = "roots";
                left = rootsIn;
            }
            if (crowsIn < left && canReach(farthest(), "crows")) {
                due = "crows";
                left = crowsIn;
            }
            if (getCurrentPhase() >= ESCALATION && thornsIn < left && players.stream().anyMatch(player -> canReach(player, "thorns"))) due = "thorns";
            if (due != null) return due;
        }
        // Nobody can step out of it while roots hold them.
        boolean slams = distance <= form().move("slam").far() && isRested("slam") && !snares.anyHeld();
        return slams && ThreadLocalRandom.current().nextDouble() < SLAM_CHANCE ? "slam" : null;
    }

    private boolean canReach(@Nullable Player player, String move) {
        if (player == null || !players.contains(player)) return false;
        double away = distance(player);
        return away >= form().move(move).near() && away <= form().move(move).far();
    }

    private @Nullable Player farthest() {
        return players.stream().max(Comparator.comparingDouble(this::distance)).orElse(null);
    }

    private int period(int ticks) {
        return (int) Math.round(getCurrentPhase() >= DESPAIR ? ticks * DESPAIR_RARER : ticks);
    }

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        // The rest of a tick in which he has died.
        if (isDeadOrDying()) return;
        doing = move.animation();
        this.frame = frame;
        switch (doing) {
            case "roots" -> {
                if (frame == 0) {
                    rootsIn = period(ROOTS_PERIOD);
                    sound(CREAK, 2, 1);
                    if (angry && feller != null) chase(feller);
                } else if (frame == ROOTS_MARKED) markRoots();
            }
            case "crows" -> {
                if (frame == 0) {
                    crowsIn = period(CROWS_PERIOD);
                    target = farthest();
                    if (target != null) chase(target);
                } else if (frame == CROWS_LEAVE) sendCrows();
            }
            case "thorns" -> {
                if (frame == 0) {
                    thornsIn = period(THORNS_PERIOD);
                    pierced.clear();
                    sound(CREAK, 3, 0.8f);
                }
                for (Ring ring : RINGS) if (frame == ring.marked()) growThorns(ring);
            }
            default -> { }
        }
    }

    private void markRoots() {
        List<Player> targets = new ArrayList<>(players.stream().filter(player -> canReach(player, "roots")).toList());
        Collections.shuffle(targets);
        if (angry && targets.remove(feller)) targets.addFirst(feller);
        angry = false;
        List<Location> places = new ArrayList<>();
        for (Player player : targets) {
            if (places.size() >= snared(getCurrentPhase())) break;
            Location place = ground(player.getLocation());
            // Circles that overlap would hit twice.
            if (places.stream().anyMatch(other -> Math.hypot(place.getX() - other.getX(), place.getZ() - other.getZ()) < 2 * ROOTS_RADIUS)) continue;
            places.add(place);
            play(place, CRACK, 1.5f, 1);
            blasts.strike(getBukkitLivingEntity(), Blasts.Area.circle(place, ROOTS_RADIUS), TelegraphStyle.NATURE, ROOTS_HIT - ROOTS_MARKED, TelegraphVolume.SPIKES, hit -> {
                play(place, ROOTS, 2, 0.6f);
                for (Player caught : hit) {
                    boolean landed = enchant(caught, ROOTS_DAMAGE);
                    // They could have killed him by that.
                    if (isDeadOrDying()) return;
                    if (landed) snares.hold(caught);
                }
            });
        }
    }

    private void sendCrows() {
        if (target == null || !players.contains(target)) target = farthest();
        if (target == null) return;
        int flight = CROWS_ARRIVE - CROWS_LEAVE;
        crows.send(getBukkitEntity().getLocation().add(0, HEIGHT * size(), 0), target, flight);
        crowsUntil = tickCount + flight + (int) Math.round(settings.crowSeconds() * 20);
    }

    private void growThorns(Ring ring) {
        Location middle = getBukkitEntity().getLocation();
        double outer = ring.outer() * size();
        Blasts.Area area = ring.inner() == 0 ? Blasts.Area.circle(middle, outer) : Blasts.Area.ring(middle, ring.inner() * size(), outer);
        blasts.strike(getBukkitLivingEntity(), area, TelegraphStyle.NATURE, THORNS_WARNING, TelegraphVolume.SPIKES, hit -> {
            sound(ROOTS, 3, 0.5f);
            for (Player player : hit) {
                // Whoever is pushed out of one ring must not take the next one as well.
                if (!pierced.add(player.getUniqueId())) continue;
                hurt(player, THORNS_DAMAGE, THORNS_PUSH);
                // A shield that has stopped them is strained all the same.
                ShieldStrain.strain(player, THORNS_STRAIN);
            }
        });
    }

    @Override
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
        if (strike.shape() != Strike.Shape.CIRCLE) return;
        sound(IMPACT, 2.5f, 0.7f);
        double wide = strike.reach() / 2;
        impact.getWorld().spawnParticle(Particle.BLOCK, impact.clone().add(0, 0.2, 0), 120, wide, 0.1, wide, impact.clone().subtract(0, 0.5, 0).getBlock().getBlockData());
    }

    private static void play(Location place, Key sound, float volume, float pitch) {
        place.getWorld().playSound(Sound.sound(sound, Sound.Source.HOSTILE, volume, pitch), place.getX(), place.getY(), place.getZ());
    }

    private static Location ground(Location place) {
        RayTraceResult hit = down(place, 0.5);
        // Uphill the way down begins inside of the ground.
        if (hit == null || hit.getHitPosition().getY() >= place.getY() + 0.49) hit = down(place, 5);
        Location ground = place.clone();
        if (hit != null) ground.setY(hit.getHitPosition().getY());
        ground.setRotation(0, 0);
        return ground;
    }

    private static @Nullable RayTraceResult down(Location place, double above) {
        return place.getWorld().rayTraceBlocks(place.clone().add(0, above, 0), new Vector(0, -1, 0), above + 8, FluidCollisionMode.NEVER, true);
    }

    private void punish(Player player) {
        if (!players.contains(player)) return;
        feller = player;
        // Every further tree keeps him interested, but only the first one brings roots early.
        if (fellingLeft == 0) {
            angry = true;
            sound(CREAK, 4, 0.8f);
        }
        fellingLeft = FELLING_TICKS;
        chase(player);
    }

    // -- What the players are told

    private void showOmen() {
        boolean rooting = doing.equals("roots") && frame >= ROOTS_MARKED && frame < ROOTS_HIT;
        int thornsEnd = RINGS.getLast().hits();
        if (rooting) show("roots", left(ROOTS_MARKED, ROOTS_HIT));
        else if (doing.equals("crows") && frame < CROWS_ARRIVE) show("crows", left(0, CROWS_ARRIVE));
        else if (doing.equals("thorns") && frame < thornsEnd) show("thorns", left(0, thornsEnd));
        else if (scene == Scene.CALL && sceneTick <= CALL_AT) show(wakes ? "totems" : "wolves", 1 - (double) sceneTick / CALL_AT);
        else omen.hide();
        if (fellingLeft > 0 && !rooting && feller != null && players.contains(feller)) {
            omen.tell(feller, Component.translatable("aether.leshy.felling"), OmenBar.Mood.DANGER, (double) fellingLeft / FELLING_TICKS);
        }
    }

    private double left(int from, int until) {
        return 1 - (double) (frame - from) / (until - from);
    }

    private void show(String key, double share) {
        omen.show(Component.translatable("aether.leshy." + key), OmenBar.Mood.DANGER, Math.clamp(share, 0, 1));
    }

    // -- Beginning and end

    /** Whoever breaks him also ends his magic. Only the rotten vines stay. */
    @Override
    protected void onBreakbarBroken() {
        super.onBreakbarBroken();
        stopMagic();
        scene = null;
        sound(CRACK, 3, 0.8f);
    }

    private void stopMagic() {
        blasts.clear();
        if (snares != null) snares.clear();
        if (crows != null) crows.clear();
        crowsUntil = 0;
        doing = "";
    }

    /** Takes away everything that he has made. */
    private void cleanUp() {
        stopFighting();
        if (totems != null) totems.clear();
        placed = false;
        for (AetherBaseMob wolf : wolves) if (!wolf.isRemoved()) wolf.remove(Entity.RemovalReason.DISCARDED);
        wolves.clear();
    }

    /** Ends his magic and forgets whom he was after. His totems and wolves stay. */
    private void stopFighting() {
        stopMagic();
        rot.clear();
        feller = null;
        fellingLeft = 0;
        angry = false;
        target = null;
        omen.hide();
    }

    /**
     * What he was doing would go on when somebody comes back, although nothing warns of it any more. Totems and wolves stay
     * until he starts again, or one step out of the fight would wake and heal every totem.
     */
    @Override
    protected void onNobodyLeft() {
        stopFighting();
        players = List.of();
        if (isAttacking()) holdBack(0);
        if (scene == null) return;
        if (scene == Scene.CALL || scene == Scene.ROAR) pending = scene;
        scene = null;
        endScene();
        gesture("idle", 5);
    }

    @Override
    protected void onReset() {
        cleanUp();
        scene = null;
        pending = null;
        pauseFactor = 1;
        resetTimes();
    }

    /**
     * Knows "blink", "totem_call" and "roar", the last two of which also skip to their part of the fight, and "totems" and
     * "wolves" besides his moves.
     */
    @Override
    public boolean rehearse(@NotNull String part) {
        switch (part) {
            case "blink" -> blinkIn = 0;
            case "totem_call", "roar" -> {
                int phase = part.equals("roar") ? DESPAIR : ESCALATION;
                stopMagic();
                stopScene();
                holdBack(0);
                skipToPhase(phase);
                enter(phase);
            }
            case "totems" -> {
                totems.clear();
                placed = true;
                totems.place(home());
            }
            case "wolves" -> callWolves();
            default -> {
                if (!super.rehearse(part)) return false;
                stopScene();
            }
        }
        return true;
    }

    private void stopScene() {
        scene = null;
        endScene();
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (isDeadOrDying()) end();
    }

    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        super.onRemoval(reason);
        end();
    }

    private void end() {
        cleanUp();
        scene = null;
        pending = null;
        if (snares != null) snares.close();
        if (crows != null) crows.close();
        if (felling != null) HandlerList.unregisterAll(felling);
        if (leaving != null) HandlerList.unregisterAll(leaving);
    }
}
