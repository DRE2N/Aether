package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.BroodSettings;
import de.erethon.aether.creature.NPCData;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.papyrus.PDamageType;
import de.erethon.spellbook.api.EffectData;
import de.erethon.spellbook.api.SpellEffect;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static de.erethon.aether.creature.boss.BroodMoves.*;

/**
 * The Broodmother, a huge spider that fights in her nest, and the nest fights with her: eggs ripen, poison takes away the
 * ground and webs the sight. Her abdomen tells what she is about to do. Every now and then she climbs a wall and throws herself
 * on somebody, and three times on one after the other, which nobody can prevent. That breaks rocks out of the ceiling, and these are the only cover when she spins
 * and shoots spikes in all directions. She has one body and one bar, but every part of the fight is denser than the last.
 */
public class BroodmotherBoss extends ActionBoss {

    private static final Key ROAR = Key.key("entity.ravager.roar");
    private static final Key HISS = Key.key("entity.spider.ambient");
    private static final Key STEPS = Key.key("entity.spider.step");
    private static final Key SPIT = Key.key("entity.llama.spit");
    private static final Key SILK_SOUND = Key.key("block.cobweb.place");
    private static final Key SPLASH = Key.key("block.honey_block.break");
    private static final Key IMPACT = Key.key("item.mace.smash_ground_heavy");
    private static final Key EXPLOSION = Key.key("entity.generic.explode");
    private static final Key JUMP = Key.key("entity.ravager.attack");
    private static final Key SPIKES = Key.key("entity.breeze.shoot");
    private static final Key WHIRR = Key.key("entity.breeze.whirl");

    private static final double VITALITY = 2;
    private static final int RISE_TICKS = 84;
    private static final double POSTURE = 0.12;

    /** The parts of the fight, by the number of thresholds she has passed. */
    private static final int FIELDS = 1;
    private static final int WRAPS = 3;
    private static final int FRENZY = 5;
    private static final double FRENZY_PAUSE = 0.75;

    private static final int MAX_POISON = 5;
    private static final String VENOM = "Venom";
    private static final int STING_POISON = 3;

    private static final int WEB_PERIOD = 320;
    private static final int WEB_TICKS = 28;
    private static final double WEB_RADIUS = 2.4;
    private static final double WEB_DAMAGE = 0.15;
    private static final int WEBS_AT_FIRST = 2;
    /** From the web until she stings whoever is caught. */
    private static final int WRAP_TICKS = 30;
    private static final int FIELD_PERIOD = 360;
    private static final int FIELD_WARNING = 28;
    private static final int FIELD_TICKS = 280;
    private static final double FIELD_RADIUS = 3;
    private static final int FIELD_COUNT = 3;
    private static final int FIRST_CLUTCH = 160;
    /** Somebody this close to her middle stands below her. */
    private static final double BELOW = 1.9;
    private static final double BEHIND = 4;

    private static final double RUN_SPEED = 0.6;
    /** How far her front feet reach when she stands at a wall. */
    private static final double WALL_REACH = 5.5;
    /** Her middle hangs that high, so the wall has to be at least five blocks higher. */
    private static final double HANG = 11;
    private static final double SLAM_RADIUS = 7;
    private static final double SLAM_DAMAGE = 0.8;
    /** Her feet must not end up in a wall. */
    private static final double SLAM_REACH = 14.5;
    /** The circle follows somebody, and then it stays where it is. */
    private static final int SLAM_FOLLOWS = 16;
    private static final int SLAM_STAYS = 30;
    private static final int NEXT_FOLLOWS = 14;
    private static final int NEXT_STAYS = 28;
    /** Chosen so that she jumps as soon as she is on the wall. */
    private static final int HUNTS_FROM = CLIMB - (SLAM_FOLLOWS + SLAM_STAYS - LEAP);
    private static final int HUNTS_AGAIN_FROM = BOUND - (NEXT_FOLLOWS + NEXT_STAYS - LEAP);
    private static final double LEAP_ARCH = 3;
    private static final double BOUND_ARCH = 2;
    private static final int PUDDLE_TICKS = 160;
    private static final double PUDDLE_RADIUS = 2.2;
    private static final int ROCK_WARNING = 30;
    private static final int ROCK_GAP = 5;
    private static final double ROCK_DAMAGE = 0.3;
    private static final int BURST_BROOD = 6;

    private static final double WAVE_DAMAGE = 0.25;
    private static final int SPIKES_PER_WAVE = 22;
    /** Blocks per tick. */
    private static final double SPIKE_SPEED = 2.4;
    /** What spells and arrows can hit. Her body is that high above the ground, and between her legs players may stand. */
    private static final EntityDimensions BODY = EntityDimensions.scalable(3.6f, 5.2f);

    private record Later(int at, Runnable what) {
    }

    /** One of her great attacks. Nothing else happens until it is over. */
    private abstract static class Great {

        /** @return whether it is over */
        abstract boolean tick();

        /** Takes away everything it has shown. */
        abstract void close();
    }

    private enum Kind { JUMP, SLAM, SLAM_LONGER, SLAM_AND_BURST, WHIRL, WHIRL_TWICE }

    private final BroodSettings settings;
    private final Blasts blasts = new Blasts();
    private final Shots shots = new Shots();
    private final List<Later> plans = new ArrayList<>();
    /** They come one after the other, if a strong group takes several parts of the fight at once. */
    private final Deque<Kind> waiting = new ArrayDeque<>();
    private @Nullable Great great;
    private @Nullable Kind current;
    private @Nullable Boulders boulders;
    private @Nullable Webs webs;
    private @Nullable Brood brood;
    private List<Player> players = List.of();
    private int webIn = WEB_PERIOD / 2;
    private int fieldsIn = FIELD_PERIOD / 4;
    private int clutchIn = FIRST_CLUTCH;
    /** Ticks until she jumps on somebody, besides the great attacks that depend on her health. */
    private int jumpIn;
    private int bites;
    /** Ticks for which she lies open after a great attack. */
    private int open;
    private int openTicks = 1;

    protected BroodmotherBoss(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        settings = BroodSettings.of(null);
    }

    public BroodmotherBoss(NPCData data, World world) {
        this(data, world, null);
    }

    public BroodmotherBoss(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, BROODING);
        settings = BroodSettings.of(data.getCfg());
        phaseThresholds = new double[]{0.75, 0.66, 0.5, 0.33, 0.25};
        postureShare = POSTURE / VITALITY;
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        boulders = new Boulders();
        webs = new Webs(getBukkitLivingEntity(), effects, settings);
        brood = new Brood(this, settings);
        jumpIn = nextJump(settings.jumpTicks(), ThreadLocalRandom.current());
        later(RISE_TICKS / 2, () -> sound(ROAR, 3, 0.6f));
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
    protected double vitality() {
        return VITALITY;
    }

    @Override
    public boolean owns(@NotNull org.bukkit.entity.Entity entity) {
        return brood != null && brood.contains(entity.getUniqueId());
    }

    private void later(int ticks, Runnable what) {
        plans.add(new Later(tickCount + ticks, what));
    }

    @Override
    protected void onPhaseStart(int phase) {
        super.onPhaseStart(phase);
        waiting.add(switch (phase) {
            case 1 -> Kind.SLAM;
            case 2 -> Kind.WHIRL;
            case 3 -> Kind.SLAM_LONGER;
            case 4 -> Kind.WHIRL_TWICE;
            default -> Kind.SLAM_AND_BURST;
        });
        if (phase == FRENZY) pauseFactor = FRENZY_PAUSE;
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        players = fighters;
        for (Later plan : List.copyOf(plans)) if (plan.at <= tickCount && plans.remove(plan)) plan.what.run();
        blasts.tick(fighters);
        shots.tick();
        boulders.tick(fighters);
        webs.tick(fighters);
        if (open > 0) open--;
        // Only between two attacks, so that none of them breaks off.
        if (jumpIn <= 0 && great == null && waiting.isEmpty() && open == 0 && !isAttacking() && !isInScene()) waiting.add(Kind.JUMP);
        if (great == null && !waiting.isEmpty() && open == 0 && !isBreakbarBroken()) begin(waiting.poll());
        // Before a great attack is over, time stands still for the eggs.
        brood.tick(fighters, great == null && !isInScene());
        if (great != null) {
            if (great.tick()) {
                great = null;
                current = null;
            }
        } else if (!isInScene() && !isBreakbarBroken()) {
            webIn--;
            fieldsIn--;
            if (open == 0) jumpIn--;
        }
        // New ones come all the time, whatever she does.
        if (--clutchIn <= 0) {
            clutchIn = settings.clutchTicks();
            brood.lay(clutch(getCurrentPhase()));
        }
        showOmen();
    }

    // -- Ordinary attacks

    @Override
    protected @Nullable String nextMove(double distance) {
        if (!waiting.isEmpty()) return null;
        if (isRested("stomp") && players.stream().anyMatch(this::isBelow)) return "stomp";
        if (webIn <= 0) return "web";
        return fieldsIn <= 0 && getCurrentPhase() >= FIELDS ? "venom" : null;
    }

    /** Nobody may be safe below or behind her. */
    private boolean isBelow(Player player) {
        double away = distance(player);
        return away < BELOW || away < BEHIND && player.getLocation().toVector().subtract(getBukkitEntity().getLocation().toVector()).setY(0).dot(facing()) < -0.5;
    }

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        switch (move.animation()) {
            case "bite" -> {
                // Every second bite is followed by another one, so that everybody can learn it.
                if (frame == 0) chainChance = ++bites % 2 == 0 ? 1 : 0;
                if (frame == 6) sound(HISS, 2, 0.5f);
            }
            case "sting" -> {
                if (frame == 4) sound(HISS, 2.5f, 0.3f);
            }
            case "web" -> {
                if (frame == 0) shootWebs();
            }
            case "venom" -> {
                if (frame == 0) spray();
            }
            default -> { }
        }
    }

    @Override
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
        if (move.animation().equals("sting")) {
            Location point = impact.clone().add(facing().multiply(6.6 * size()));
            sound(IMPACT, 2, 0.9f);
            dust(point, 50, 0.6);
            point.getWorld().spawnParticle(Particle.ITEM_SLIME, point, 25, 0.5, 0.2, 0.5, 0.1);
        } else if (move.animation().equals("stomp")) {
            sound(IMPACT, 1.6f, 1.1f);
            Telegraph.circle(impact, strike.reach() * size()).by(getBukkitLivingEntity()).style(TelegraphStyle.QUAKE).strike(8).show();
            dust(impact, 80, 3);
        }
    }

    @Override
    protected void onHit(@NotNull BossMove move, @NotNull Player player) {
        if (move.animation().equals("bite")) poison(player, 1);
        else if (move.animation().equals("sting")) poison(player, STING_POISON);
    }

    private static void dust(Location place, int count, double wide) {
        place.getWorld().spawnParticle(Particle.BLOCK, place.clone().add(0, 0.2, 0), count, wide, 0.1, wide, place.clone().subtract(0, 0.5, 0).getBlock().getBlockData());
    }

    /** It adds up, and the oldest of it makes room for the new. */
    private void poison(Player player, int stacks) {
        EffectData venom = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(VENOM);
        if (venom == null) return;
        for (SpellEffect effect : player.getEffects()) {
            if (effect.data == venom && effect.getStacks() + stacks > MAX_POISON) effect.setStacks(MAX_POISON - stacks);
        }
        player.addEffect(getBukkitLivingEntity(), venom, settings.poisonTicks(), stacks);
    }

    private void shootWebs() {
        webIn = WEB_PERIOD;
        List<Player> targets = new ArrayList<>(players);
        Collections.shuffle(targets);
        if (getCurrentPhase() < WRAPS) targets = targets.subList(0, Math.min(WEBS_AT_FIRST, targets.size()));
        List<Player> caught = new ArrayList<>();
        for (Player target : targets) {
            Location place = ground(target.getLocation());
            blasts.strike(getBukkitLivingEntity(), Blasts.Area.circle(place, WEB_RADIUS), TelegraphStyle.STEEL, WEB_TICKS, TelegraphVolume.NONE, hit -> {
                place.getWorld().spawnParticle(Particle.BLOCK, place.clone().add(0, 0.3, 0), 40, 1.2, 0.2, 1.2, Material.COBWEB.createBlockData());
                for (Player player : hit) {
                    if (!hurt(player, WEB_DAMAGE, 0)) continue;
                    webs.cover(player);
                    caught.add(player);
                }
            });
            later(14, () -> shots.fly(Shots.Kind.SILK, getBukkitEntity().getLocation().add(facing().multiply(2.2)).add(0, 1.6, 0), place.clone().add(0, 0.3, 0), WEB_TICKS - 14, 3));
        }
        later(14, () -> sound(SILK_SOUND, 2.5f, 0.5f));
        if (getCurrentPhase() >= WRAPS) later(WEB_TICKS + WRAP_TICKS, () -> wrap(caught));
    }

    /** Whoever is caught gets the sting. Whoever stepped aside only sees an ordinary attack. */
    private void wrap(List<Player> caught) {
        if (great != null || !waiting.isEmpty() || isInScene() || isBreakbarBroken()) return;
        double far = form().move("sting").far();
        caught.stream().filter(players::contains).filter(player -> distance(player) <= far).min(Comparator.comparingDouble(this::distance)).ifPresent(player -> {
            chase(player);
            begin("sting", 6);
        });
    }

    private void spray() {
        fieldsIn = FIELD_PERIOD;
        List<Location> below = new ArrayList<>(players.stream().map(Player::getLocation).toList());
        Collections.shuffle(below);
        List<Location> places = Blasts.apart(below.subList(0, Math.min(FIELD_COUNT, below.size())), home(), NEST - 2 * FIELD_RADIUS, FIELD_RADIUS, FIELD_COUNT, ThreadLocalRandom.current());
        for (Location spot : places) {
            Location place = ground(spot);
            Blasts.Area area = Blasts.Area.circle(place, FIELD_RADIUS);
            blasts.strike(getBukkitLivingEntity(), area, TelegraphStyle.NATURE, FIELD_WARNING, TelegraphVolume.NONE, hit -> {
                sound(SPLASH, 2, 0.6f);
                puddle(area, FIELD_TICKS);
                hit.forEach(player -> poison(player, 1));
            });
            later(FIELD_WARNING - 14, () -> shots.fly(Shots.Kind.VENOM, getBukkitEntity().getLocation().add(facing().multiply(-2)).add(0, 7.5, 0), place, 14, 4));
        }
        later(FIELD_WARNING - 14, () -> sound(SPIT, 3, 0.6f));
    }

    private void puddle(Blasts.Area area, int ticks) {
        area.place().getWorld().spawnParticle(Particle.ITEM_SLIME, area.place().clone().add(0, 0.3, 0), 40, area.reach() / 2, 0.2, area.reach() / 2, 0.1);
        blasts.pool(getBukkitLivingEntity(), area, TelegraphStyle.NATURE, ticks, inside -> inside.forEach(player -> poison(player, 1)));
    }

    private Location ground(Location place) {
        RayTraceResult hit = place.getWorld().rayTraceBlocks(place.clone().add(0, 0.5, 0), new Vector(0, -1, 0), 8, FluidCollisionMode.NEVER, true);
        Location ground = place.clone();
        ground.setY(hit == null ? home().getY() : hit.getHitPosition().getY());
        ground.setRotation(0, 0);
        return ground;
    }

    // -- Great attacks

    private void begin(Kind kind) {
        // Nobody could do what she asks for with poison and webs around.
        clearGround();
        standBy();
        current = kind;
        // Counted from her last great attack, whichever it was.
        jumpIn = nextJump(settings.jumpTicks(), ThreadLocalRandom.current());
        great = switch (kind) {
            case JUMP -> new Slam(1, false);
            case SLAM -> new Slam(jumps(1), false);
            case SLAM_LONGER -> new Slam(jumps(3), false);
            case SLAM_AND_BURST -> new Slam(jumps(FRENZY), true);
            case WHIRL -> new Whirl(false);
            case WHIRL_TWICE -> new Whirl(true);
        };
    }

    private void clearGround() {
        blasts.clear();
        shots.clear();
        plans.clear();
    }

    /** She lies there and can be hurt. */
    private void lieOpen(String animation) {
        endScene();
        begin(animation, 0);
        open = openTicks = form().move(animation).ticks();
    }

    private void face(float yaw) {
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    private static float yaw(Vector way) {
        return (float) Math.toDegrees(Math.atan2(-way.getX(), way.getZ()));
    }

    /** While she climbs and jumps, nothing but these attacks moves her. */
    private void hover(boolean floats) {
        setNoGravity(floats);
        noPhysics = floats;
        setDeltaMovement(0, 0, 0);
        resetFallDistance();
    }

    private void place(Location place) {
        setDeltaMovement(0, 0, 0);
        resetFallDistance();
        setPos(place.getX(), place.getY(), place.getZ());
    }

    private static Location between(Location from, Location to, double part, double arch) {
        return from.clone().add(to.clone().subtract(from).multiply(part)).add(0, 4 * arch * part * (1 - part), 0);
    }

    private static double soft(double part) {
        double t = Math.clamp(part, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Turns from one direction to another the short way. */
    private static float turned(float from, float to, double part) {
        return (float) (from + net.minecraft.util.Mth.wrapDegrees(to - from) * part);
    }

    /** She runs along the ground to where one of the great attacks begins. */
    private final class Run {
        private final Location from = getBukkitEntity().getLocation();
        private final Location to;
        private final float yaw = getYRot();
        private final int ticks;
        private int tick;

        private Run(Location to) {
            this.to = to;
            ticks = (int) Math.clamp(Math.ceil(Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ()) / RUN_SPEED), 6, 48);
            gesture("run", 3);
        }

        private boolean tick() {
            tick++;
            if (tick % 3 == 0) sound(STEPS, 2, 0.5f);
            Vector way = to.toVector().subtract(from.toVector()).setY(0);
            if (way.lengthSquared() > 1) face(turned(yaw, yaw(way), Math.min(1, tick / 6.0)));
            place(between(from, to, (double) tick / ticks, 0));
            return tick >= ticks;
        }
    }

    /**
     * She climbs a wall, chooses somebody and throws herself on them, and then the same from the next wall. The circle can be
     * led: whoever it follows can bring it to a clutch of eggs.
     */
    private final class Slam extends Great {

        private enum Stage { RUN, CLIMB, HANG, LEAP, BOUND }

        private final int jumps;
        private final boolean bursts;
        private final Run run;
        private Stage stage = Stage.RUN;
        private int tick;
        private int wall;
        /** On the wall, where she hangs. */
        private Location hang;
        private Location from;
        private float wallYaw;
        private float yaw;
        private @Nullable Player victim;
        private @Nullable Telegraph mark;
        private Location target;
        /** Ticks until she lands, or 0 while she has not chosen anybody. */
        private int landsIn;
        private int stays;
        private int total;
        private int landings;

        private Slam(int jumps, boolean bursts) {
            this.jumps = jumps;
            this.bursts = bursts;
            // The way to the walls has to be free.
            boulders.breakAll();
            sound(ROAR, 3, 0.8f);
            Location here = getBukkitEntity().getLocation();
            wall = 0;
            for (int i = 1; i < WALLS.size(); i++) if (at(home(), WALLS.get(i), NEST).distanceSquared(here) < at(home(), WALLS.get(wall), NEST).distanceSquared(here)) wall = i;
            findWall();
            run = new Run(foot());
        }

        private void findWall() {
            Vector way = way(WALLS.get(wall));
            double far = NEST;
            RayTraceResult hit = home().getWorld().rayTraceBlocks(home().add(way.clone().multiply(8)).add(0, HANG, 0), way, NEST, FluidCollisionMode.NEVER, true);
            if (hit != null) far = Math.hypot(hit.getHitPosition().getX() - home().getX(), hit.getHitPosition().getZ() - home().getZ());
            hang = home().add(way.clone().multiply(far - 0.1)).add(0, HANG, 0);
            wallYaw = yaw(way);
        }

        private Location foot() {
            Location foot = hang.clone().subtract(way(WALLS.get(wall)).multiply(WALL_REACH));
            foot.setY(home().getY());
            return foot;
        }

        @Override
        boolean tick() {
            tick++;
            if (landsIn > 0) hunt();
            switch (stage) {
                case RUN -> {
                    if (run.tick()) enter(Stage.CLIMB, "climb", 3);
                }
                case CLIMB -> climb();
                case HANG -> {
                    place(hang);
                    if (tick % 16 == 1) sound(HISS, 2.5f, 0.4f);
                }
                case LEAP -> leap();
                case BOUND -> bound();
            }
            if (stage != Stage.LEAP && landsIn == LEAP) enter(Stage.LEAP, "leap", 2);
            return stage == Stage.LEAP && landsIn == 0 && land();
        }

        private void enter(Stage next, String animation, int fade) {
            stage = next;
            tick = 0;
            from = getBukkitEntity().getLocation();
            yaw = getYRot();
            if (next != Stage.RUN) hover(true);
            if (next == Stage.LEAP) sound(HISS, 3, 0.8f);
            gesture(animation, fade);
        }

        private void climb() {
            face(turned(yaw, wallYaw, Math.min(1, tick / 5.0)));
            double up = tick <= ON_WALL ? WALL_REACH * soft((double) tick / ON_WALL) : WALL_REACH + (HANG - WALL_REACH) * soft((double) (tick - ON_WALL) / (HIGH - ON_WALL));
            Location place = between(from, hang, soft((double) tick / ON_WALL), 0);
            place.setY(home().getY() + up);
            place(place);
            if (tick % 5 == 0) sound(STEPS, 2.5f, 0.4f);
            if (tick == HUNTS_FROM) choose(SLAM_FOLLOWS, SLAM_STAYS);
            if (tick >= CLIMB && landsIn != LEAP) enter(Stage.HANG, "hang", 3);
        }

        private void choose(int follows, int stays) {
            this.stays = stays;
            total = landsIn = follows + stays;
            victim = anybody(victim);
            target = reachable(victim);
            mark = Telegraph.circle(target, SLAM_RADIUS).by(getBukkitLivingEntity()).style(TelegraphStyle.QUAKE).volume(TelegraphVolume.ROCKS).timer().charge(total).show();
        }

        /** Somebody else than the last time, if there is anybody else. */
        private Player anybody(@Nullable Player last) {
            List<Player> others = players.stream().filter(player -> player != last).toList();
            List<Player> possible = others.isEmpty() ? players : others;
            return possible.get(ThreadLocalRandom.current().nextInt(possible.size()));
        }

        /** Where she would land if she wanted to hit that player. */
        private Location reachable(Player player) {
            Vector away = player.getLocation().toVector().subtract(home().toVector()).setY(0);
            if (away.length() > SLAM_REACH) away.normalize().multiply(SLAM_REACH);
            return home().add(away);
        }

        private void hunt() {
            landsIn--;
            if (landsIn >= stays) {
                if (!players.contains(victim)) victim = anybody(victim);
                target = reachable(victim);
                mark.move(target);
            }
            if (landsIn == stays) sound(ROAR, 3, 1.1f);
            if (landings == jumps - 1 && !bursts && landsIn == ROCK_WARNING / 2) dropRocks(ROCK_WARNING / 2, target);
        }

        private void leap() {
            if (tick < LEAP_OFF) {
                place(hang);
                return;
            }
            if (tick == LEAP_OFF) {
                sound(JUMP, 3, 0.5f);
                from = getBukkitEntity().getLocation();
            }
            // The animation takes back half a turn, because she leaves the wall with her back to the nest.
            double part = Math.clamp((double) (tick - LEAP_OFF) / LEAP_TURN, 0, 1);
            Vector way = target.toVector().subtract(hang.toVector()).setY(0);
            float aside = way.lengthSquared() < 1 ? 0 : net.minecraft.util.Mth.wrapDegrees(yaw(way) - wallYaw - 180);
            face((float) (wallYaw + (180 + aside) * part));
            place(between(from, target, Math.min(1, (double) (tick - LEAP_OFF) / (LEAP - LEAP_OFF)), LEAP_ARCH));
        }

        /** @return whether it is over */
        private boolean land() {
            landings++;
            hover(false);
            place(target);
            mark = null;
            impact();
            if (landings < jumps) {
                int next = wall;
                for (int i = 0; i < WALLS.size(); i++) {
                    if (i != wall && (next == wall || at(home(), WALLS.get(i), NEST).distanceSquared(target) < at(home(), WALLS.get(next), NEST).distanceSquared(target))) next = i;
                }
                wall = next;
                findWall();
                enter(Stage.BOUND, "bound", 1);
                return false;
            }
            if (bursts) burst();
            lieOpen("splash");
            return true;
        }

        private void impact() {
            sound(IMPACT, 4, 0.5f);
            sound(EXPLOSION, 3, 0.6f);
            dust(target, 260, 4);
            target.getWorld().spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, target.clone().add(0, 0.4, 0), 40, 4, 0.2, 4, 0.03);
            Telegraph.circle(target, SLAM_RADIUS).by(getBukkitLivingEntity()).aura().style(TelegraphStyle.QUAKE).volume(TelegraphVolume.WAVE).strike(12).show();
            for (Player player : players) {
                Location place = player.getLocation();
                // Exactly as far as the circle, so that nobody is hit who stands outside of it.
                boolean inside = Math.hypot(place.getX() - target.getX(), place.getZ() - target.getZ()) <= SLAM_RADIUS;
                if (inside && Math.abs(place.getY() - target.getY()) <= 3) hurt(player, SLAM_DAMAGE, 1);
            }
            for (Location egg : brood.crush(target, SLAM_RADIUS)) puddle(Blasts.Area.circle(egg, PUDDLE_RADIUS), PUDDLE_TICKS);
        }

        /** Backwards up to the next wall, so that she arrives with her head down and can jump at once. */
        private void bound() {
            if (tick <= BOUND_OFF) face(turned(yaw, wallYaw + 180, (double) tick / BOUND_OFF));
            else {
                if (tick == BOUND_OFF + 1) sound(JUMP, 3, 0.7f);
                double part = Math.min(1, (double) (tick - BOUND_OFF) / BOUND_FLIGHT);
                // The animation takes this back as well.
                face((float) (wallYaw + 180 * (1 - part)));
                place(between(from, hang, part, BOUND_ARCH));
            }
            if (tick == HUNTS_AGAIN_FROM) choose(NEXT_FOLLOWS, NEXT_STAYS);
            if (tick >= BOUND && landsIn != LEAP) enter(Stage.HANG, "hang", 3);
        }

        private void burst() {
            changeForm(SPENT);
            sound(SPLASH, 3, 0.5f);
            Location back = target.clone().add(0, 4, 0);
            back.getWorld().spawnParticle(Particle.ITEM_SLIME, back, 120, 1.5, 1, 1.5, 0.2);
            Vector behind = facing().multiply(-4);
            for (int i = 0; i < BURST_BROOD; i++) brood.hatch(target.clone().add(behind).add(way(i * 60).multiply(2)), 1);
        }

        @Override
        void close() {
            if (mark != null) mark.close();
            hover(false);
        }

        private double share() {
            return total == 0 ? 1 : (double) landsIn / total;
        }
    }

    /** Rocks of all sizes anywhere in the nest, each with a mark of its own. */
    private void dropRocks(int warning, Location her) {
        int ticks = warning;
        for (Rock rock : rocks(home(), her, ThreadLocalRandom.current())) {
            ticks += ROCK_GAP;
            boulders.drop(rock, ticks);
            blasts.strike(getBukkitLivingEntity(), Blasts.Area.circle(rock.place(), rock.size().impact()), TelegraphStyle.QUAKE, ticks, TelegraphVolume.NONE, hit -> hit.forEach(player -> hurt(player, ROCK_DAMAGE, 0.6)));
        }
    }

    /**
     * She spins in the middle and shoots spikes in all directions. Only rocks help, and those that helped break afterwards.
     * The second time she jumps aside after the first spikes, so that everybody has to find another side. Nothing on the
     * ground tells where it is safe, because everybody should watch her.
     */
    private final class Whirl extends Great {

        private enum Stage { ROCKS, RUN, SPIN, HOP }

        private final boolean twice;
        private Stage stage;
        private @Nullable Run run;
        private int tick;
        private int wind;
        private int spins;
        private Location middle = home();
        private Location from;
        private int ready;
        private int wait;

        private Whirl(boolean twice) {
            this.twice = twice;
            sound(ROAR, 3, 1);
            if (boulders.standing().isEmpty()) {
                // They are missing if somebody tests this part, and without them nobody could survive.
                stage = Stage.ROCKS;
                dropRocks(ROCK_WARNING, getBukkitEntity().getLocation());
                gesture("call", 4);
            } else go();
        }

        private void go() {
            stage = Stage.RUN;
            run = new Run(home());
            tick = 0;
            wait = ready = run.ticks + WHIRL_WIND;
        }

        @Override
        boolean tick() {
            tick++;
            if (wait > 0) wait--;
            switch (stage) {
                case ROCKS -> {
                    if (tick >= ROCK_WARNING + 6 * ROCK_GAP) go();
                }
                case RUN -> {
                    if (run.tick()) spin("whirl", WHIRL_WIND, 4);
                }
                case SPIN -> {
                    place(middle);
                    return tickSpin();
                }
                case HOP -> {
                    place(between(from, middle, Math.clamp((double) (tick - HOP_OFF) / HOP_FLIGHT, 0, 1), 2));
                    if (tick >= HOP) spin("whirl2", WHIRL_AGAIN_WIND, 3);
                }
            }
            return false;
        }

        private void spin(String animation, int wind, int fade) {
            stage = Stage.SPIN;
            tick = 0;
            this.wind = wind;
            gesture(animation, fade);
        }

        private boolean tickSpin() {
            if (tick > wind / 3 && tick < wind && tick % Math.max(4, 14 - 12 * tick / wind) == 0) {
                sound(WHIRR, 2, 0.6f + 0.8f * tick / wind);
                Location sting = middle.clone().add(way(tick * 32).multiply(3.5)).add(0, 5, 0);
                sting.getWorld().spawnParticle(Particle.ITEM_SLIME, sting, 6, 0.3, 0.3, 0.3, 0.1);
            }
            int since = tick - wind;
            if (since >= 0 && since % WAVE_GAP == 0 && since / WAVE_GAP < WAVES) wave(since / WAVE_GAP);
            if (since < WAVES * WAVE_GAP) return false;
            if (twice && spins++ == 0) {
                stage = Stage.HOP;
                tick = 0;
                from = getBukkitEntity().getLocation();
                middle = aside(home(), boulders.standing(), ThreadLocalRandom.current());
                gesture("hop", 3);
                sound(JUMP, 2.5f, 0.9f);
                wait = ready = HOP + WHIRL_AGAIN_WIND;
                return false;
            }
            boulders.breakUsed();
            lieOpen("dizzy");
            return true;
        }

        private void wave(int number) {
            sound(SPIKES, 3, 0.8f);
            Location eye = middle.clone().add(0, 1.2, 0);
            for (int i = 0; i < SPIKES_PER_WAVE; i++) {
                Vector way = way((i + number * 0.37) * 360 / SPIKES_PER_WAVE);
                double far = boulders.free(middle, way, NEST - 1);
                shots.fly(Shots.Kind.SPIKE, eye.clone().add(way.clone().multiply(2)), eye.clone().add(way.clone().multiply(far)), (int) Math.max(1, Math.round((far - 2) / SPIKE_SPEED)), 0);
            }
            Location origin = middle;
            for (Player player : players) {
                int flight = (int) Math.round(Math.hypot(player.getX() - middle.getX(), player.getZ() - middle.getZ()) / SPIKE_SPEED);
                later(flight, () -> {
                    if (!players.contains(player) || boulders.covers(origin, player)) return;
                    if (hurt(player, WAVE_DAMAGE, 0.2, PDamageType.MAGIC)) poison(player, 1);
                });
            }
        }

        @Override
        void close() {
            hover(false);
        }
    }

    // -- What the players are told

    private void showOmen() {
        if (great instanceof Slam slam && slam.landsIn > 0) {
            omen.show(Component.translatable("aether.brood.slam"), OmenBar.Mood.DEADLY, slam.share());
            if (slam.landsIn >= slam.stays && slam.victim != null) omen.tell(slam.victim, Component.translatable("aether.brood.slam.you"), OmenBar.Mood.DEADLY, slam.share());
            return;
        }
        if (great instanceof Slam) {
            omen.show(Component.translatable("aether.brood.climb"), OmenBar.Mood.DANGER, 1);
            return;
        }
        if (great instanceof Whirl whirl && whirl.stage != Whirl.Stage.ROCKS) {
            double share = (double) whirl.wait / Math.max(1, whirl.ready);
            omen.show(Component.translatable("aether.brood.whirl"), OmenBar.Mood.DANGER, share);
            for (Player player : players) if (boulders.isBehind(whirl.middle, player)) omen.tell(player, Component.translatable("aether.brood.covered"), OmenBar.Mood.CHANCE, share);
            return;
        }
        for (Player player : players) {
            double web = webs.left(player);
            if (web > 0) omen.tell(player, Component.translatable("aether.brood.web"), OmenBar.Mood.DANGER, web);
        }
        double knocking = brood.knocking();
        if (open > 0) omen.show(Component.translatable("aether.brood.open"), OmenBar.Mood.CHANCE, (double) open / openTicks);
        else if (knocking >= 0) omen.show(Component.translatable("aether.brood.eggs"), OmenBar.Mood.DANGER, knocking);
        else omen.hide();
    }

    // -- Beginning and end

    private void stopEverything() {
        if (great != null) great.close();
        great = null;
        clearGround();
        if (webs != null) webs.clear();
        omen.hide();
        open = 0;
    }

    /** Nobody is left to jump on. She goes on with it when somebody comes back. */
    @Override
    protected void onNobodyLeft() {
        if (great == null) return;
        Kind interrupted = current;
        stopEverything();
        place(home());
        endScene();
        gesture("idle", 5);
        waiting.addFirst(interrupted);
    }

    @Override
    protected void onReset() {
        stopEverything();
        waiting.clear();
        brood.clear();
        boulders.clear();
        pauseFactor = 1;
        webIn = WEB_PERIOD / 2;
        fieldsIn = FIELD_PERIOD / 4;
        clutchIn = FIRST_CLUTCH;
        jumpIn = nextJump(settings.jumpTicks(), ThreadLocalRandom.current());
        bites = 0;
    }

    /**
     * Knows "jump", which she does at any time, "slam", "slam2" with one more jump, "slam3" with the most of them, after which her brood bursts, "whirl",
     * "whirl2" with two salvos, "eggs", "hatch" and "rocks" besides her moves.
     */
    @Override
    public boolean rehearse(@NotNull String part) {
        Kind kind = switch (part) {
            case "jump" -> Kind.JUMP;
            case "slam" -> Kind.SLAM;
            case "slam2" -> Kind.SLAM_LONGER;
            case "slam3" -> Kind.SLAM_AND_BURST;
            case "whirl" -> Kind.WHIRL;
            case "whirl2" -> Kind.WHIRL_TWICE;
            default -> null;
        };
        boolean helps = List.of("eggs", "hatch", "rocks").contains(part);
        if (kind == null && !helps) return super.rehearse(part);
        if (helps) {
            if (part.equals("eggs")) brood.lay(clutch(getCurrentPhase()));
            else if (part.equals("hatch")) brood.hatch(home(), settings.hatchlings());
            else {
                boulders.breakAll();
                dropRocks(ROCK_WARNING, getBukkitEntity().getLocation());
            }
            return true;
        }
        stopEverything();
        waiting.clear();
        if (kind != Kind.JUMP) {
            if (form() != BROODING) changeForm(BROODING);
            skipToPhase(switch (kind) {
                case JUMP, SLAM -> 1;
                case WHIRL -> 2;
                case SLAM_LONGER -> 3;
                case WHIRL_TWICE -> 4;
                case SLAM_AND_BURST -> FRENZY;
            });
        }
        standBy();
        endScene();
        waiting.add(kind);
        return true;
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (!isDeadOrDying()) return;
        if (brood != null) brood.perish();
        end();
    }

    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        super.onRemoval(reason);
        end();
    }

    private void end() {
        stopEverything();
        waiting.clear();
        if (brood != null) brood.clear();
        if (boulders != null) boulders.clear();
        if (webs != null) webs.close();
    }
}
