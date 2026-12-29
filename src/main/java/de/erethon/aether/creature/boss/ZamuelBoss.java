package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.CryptSettings;
import de.erethon.aether.creature.NPCData;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.api.EffectData;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

import static de.erethon.aether.creature.boss.ZamuelMoves.*;

/**
 * Zamuel, who guards the way below the cathedral of Rotterswall. He fights with sword and shield on a platform that he
 * never leaves: he hits the ground around him and runs down whoever stands far away. Later a dome around him throws
 * projectiles back, so that one has to come close.
 */
public class ZamuelBoss extends ActionBoss {

    private static final Key IMPACT = Key.key("item.mace.smash_ground_heavy");
    private static final Key STEPS = Key.key("entity.iron_golem.step");
    private static final Key CRY = Key.key("entity.ravager.roar");
    private static final Key BRAKE = Key.key("item.shield.block");
    private static final Key RAISE = Key.key("block.beacon.activate");

    private static final double VITALITY = 2;
    private static final int RISE_TICKS = 84;
    private static final double POSTURE = 0.13;

    /** The parts of the fight, by the number of thresholds he has passed. */
    private static final int DOME = 1;
    private static final int FRENZY = 2;
    private static final double FRENZY_PAUSE = 0.8;

    private static final int CHARGE_PERIOD = 180;
    private static final double CHARGE_FROM = 4;
    private static final double CHARGE_DAMAGE = 0.15;
    private static final int QUAKE_PERIOD = 280;
    private static final int SLOW_TICKS = 80;
    private static final int DOME_PERIOD = 600;
    private static final int DOME_UP = 20;

    private final CryptSettings settings;
    private final ReflectingDome dome;
    private List<Player> players = List.of();
    private @Nullable Location middle;
    private int chargeIn = CHARGE_PERIOD;
    private int quakeIn = QUAKE_PERIOD;
    private int domeIn;
    /** The move of which he has shown a frame last, and that frame. */
    private String doing = "";
    private int frame;
    private @Nullable Player target;
    private @Nullable Telegraph lane;
    private double laneLength;
    private double run;
    /** Whether this charge is the second one in a row. */
    private boolean again;

    protected ZamuelBoss(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        settings = CryptSettings.of(null);
        dome = new ReflectingDome(this, settings);
    }

    public ZamuelBoss(NPCData data, World world) {
        this(data, world, null);
    }

    public ZamuelBoss(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, ZAMUEL);
        settings = CryptSettings.of(data.getCfg());
        dome = new ReflectingDome(this, settings);
        phaseThresholds = new double[]{0.66, 0.33};
        postureShare = POSTURE / VITALITY;
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        middle = home();
        var resistance = getBukkitLivingEntity().getAttribute(Attribute.KNOCKBACK_RESISTANCE);
        if (resistance != null) resistance.setBaseValue(1);
    }

    @Override
    protected int riseTicks() {
        return RISE_TICKS;
    }

    @Override
    protected double vitality() {
        return VITALITY;
    }

    @Override
    public void tick() {
        super.tick();
        if (middle != null && !isDeadOrDying() && !isRemoved()) stayOnPlatform();
    }

    /** Nothing gets him off the platform. */
    private void stayOnPlatform() {
        double x = getX() - middle.getX(), z = getZ() - middle.getZ();
        double far = Math.hypot(x, z);
        if (far <= ARENA && getY() >= middle.getY()) return;
        double part = far > ARENA ? ARENA / far : 1;
        if (getY() < middle.getY()) setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
        setPos(middle.getX() + x * part, Math.max(getY(), middle.getY()), middle.getZ() + z * part);
    }

    @Override
    protected void onPhaseStart(int phase) {
        super.onPhaseStart(phase);
        if (phase == DOME) domeIn = 0;
        if (phase >= FRENZY) pauseFactor = FRENZY_PAUSE;
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        players = fighters;
        dome.tick(fighters);
        if (!isAttacking() || isBreakbarBroken()) {
            doing = "";
            closeLane();
        }
        if (!isInScene() && !isBreakbarBroken()) {
            chargeIn--;
            quakeIn--;
            domeIn--;
        }
        showOmen();
    }

    private void showOmen() {
        if (doing.equals("charge")) {
            double share = frame < RUN_FROM ? 1 - (double) frame / RUN_FROM : 1 - (double) (frame - RUN_FROM) / (RUN_UNTIL - RUN_FROM);
            show("charge", OmenBar.Mood.DANGER, share);
        } else if (doing.equals("brake")) {
            show("open", OmenBar.Mood.CHANCE, 1 - (double) frame / form().move("brake").ticks());
        } else if (dome.isUp()) {
            show("dome", OmenBar.Mood.CHANCE, dome.share());
        } else omen.hide();
    }

    private void show(String key, OmenBar.Mood mood, double share) {
        omen.show(Component.translatable("aether.crypt." + key), mood, Math.clamp(share, 0, 1));
    }

    @Override
    protected @Nullable String nextMove(double distance) {
        if (getCurrentPhase() >= DOME && domeIn <= 0) return "dome";
        if (chargeIn <= 0) {
            Player far = farthest();
            if (far != null && distance(far) * size() >= CHARGE_FROM) return "charge";
        }
        return quakeIn <= 0 && players.stream().anyMatch(player -> distance(player) < form().move("quake").far()) ? "quake" : null;
    }

    private @Nullable Player farthest() {
        return players.stream().max(Comparator.comparingDouble(this::distance)).orElse(null);
    }

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        doing = move.animation();
        this.frame = frame;
        if (!doing.equals("charge")) closeLane();
        switch (doing) {
            case "quake" -> {
                if (frame == 0) quakeIn = QUAKE_PERIOD;
            }
            case "charge" -> charge(frame);
            case "dome" -> {
                if (frame == 0) {
                    domeIn = DOME_PERIOD;
                    sound(CRY, 2.5f, 0.8f);
                } else if (frame == DOME_UP) {
                    sound(RAISE, 3, 1.4f);
                    dome.open();
                }
            }
            default -> { }
        }
    }

    private void charge(int frame) {
        if (frame == 0) {
            chargeIn = CHARGE_PERIOD;
            run = 0;
            target = farthest();
            if (target != null) chase(target);
            sound(CRY, 3, 1.1f);
        }
        if (frame < RUN_FROM) {
            showLane(RUN_FROM - frame);
            return;
        }
        closeLane();
        if (frame > RUN_FROM) steer();
        Vector way = facing();
        double speed = speed(frame);
        Location place = getBukkitEntity().getLocation();
        // The players are hit where he is now, also if he stops here.
        if (ram(way)) {
            stop();
            again = false;
            begin("bash", 3);
        } else if (frame >= RUN_UNTIL || Math.hypot(getX() + way.getX() * speed - middle.getX(), getZ() + way.getZ() * speed - middle.getZ()) > ARENA) {
            stop();
            miss();
        } else {
            run += speed;
            setDeltaMovement(way.getX() * speed, getDeltaMovement().y, way.getZ() * speed);
            if (frame % 4 == 0) {
                sound(STEPS, 2, 0.8f);
                place.getWorld().spawnParticle(Particle.BLOCK, place.clone().add(0, 0.2, 0), 12, 0.6, 0.1, 0.6, place.clone().subtract(0, 0.5, 0).getBlock().getBlockData());
            }
        }
    }

    private void steer() {
        if (target == null || !players.contains(target)) return;
        float wanted = (float) Math.toDegrees(Math.atan2(getX() - target.getX(), target.getZ() - getZ()));
        float yaw = Mth.approachDegrees(getYRot(), wanted, STEERING);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    /** @return whether his shield has hurt somebody */
    private boolean ram(Vector way) {
        boolean landed = false;
        double push = pushSpeed(pushDistance(run));
        for (Player player : players) {
            Location place = player.getLocation();
            double x = (place.getX() - getX()) / size(), z = (place.getZ() - getZ()) / size();
            if (!rams(x * way.getX() + z * way.getZ(), x * way.getZ() - z * way.getX(), place.getY() - getY())) continue;
            if (!nip(player, CHARGE_DAMAGE)) continue;
            player.setVelocity(way.clone().multiply(push).setY(PUSH_UP));
            if (form().hit() != null) player.getWorld().playSound(Sound.sound(form().hit(), Sound.Source.HOSTILE, 1.2f, 1), player);
            landed = true;
        }
        return landed;
    }

    private void stop() {
        setDeltaMovement(0, getDeltaMovement().y, 0);
    }

    /** Late in the fight he turns round and charges once more. */
    private void miss() {
        if (getCurrentPhase() >= FRENZY && !again) {
            again = true;
            begin("charge", 3);
            return;
        }
        again = false;
        sound(BRAKE, 3, 0.5f);
        sound(IMPACT, 2, 1.2f);
        begin("brake", 3);
    }

    /** Where he is going to run, as far as the platform reaches. */
    private void showLane(int ticks) {
        Location feet = getBukkitEntity().getLocation();
        Vector way = facing();
        double length = toEdge(getX() - middle.getX(), getZ() - middle.getZ(), way.getX(), way.getZ(), ARENA);
        if (length < 0.5) {
            closeLane();
            return;
        }
        // The length of a lane cannot change, so it is laid anew once he has turned far enough.
        if (lane == null || Math.abs(length - laneLength) > 1) {
            closeLane();
            laneLength = length;
            lane = Telegraph.lane(feet, way, length, LANE_WIDTH * size()).by(getBukkitLivingEntity()).charge(ticks).show();
        } else {
            lane.face(way);
            lane.move(feet.add(way.multiply(laneLength / 2)));
        }
    }

    private void closeLane() {
        if (lane != null) lane.close();
        lane = null;
    }

    @Override
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
        if (!move.animation().equals("quake")) return;
        sound(IMPACT, 3, 0.7f);
        Telegraph.circle(impact, strike.reach() * size()).by(getBukkitLivingEntity()).aura().style(TelegraphStyle.QUAKE).volume(TelegraphVolume.WAVE).strike(10).show();
        impact.getWorld().spawnParticle(Particle.BLOCK, impact.clone().add(0, 0.2, 0), 140, 3.5, 0.1, 3.5, impact.clone().subtract(0, 0.5, 0).getBlock().getBlockData());
    }

    @Override
    protected void onHit(@NotNull BossMove move, @NotNull Player player) {
        if (!move.animation().equals("quake")) return;
        EffectData slow = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID("Slow");
        if (slow != null) player.addEffect(getBukkitLivingEntity(), slow, SLOW_TICKS, 1);
    }

    // -- The dome

    /** While a projectile hits him that the dome throws back, nothing of it counts: no damage, posture or effect. */
    public boolean isReflecting() {
        return dome.isReflecting();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        if (!dome.isReflecting()) return super.hurtServer(level, source, amount, type);
        dome.measure(source, amount, type);
        return false;
    }

    @Override
    protected boolean canBeBroken() {
        return !dome.isReflecting();
    }

    @Override
    public void damageBreakbar(double amount) {
        if (!dome.isReflecting()) super.damageBreakbar(amount);
    }

    // -- The end

    @Override
    protected void onBreakbarBroken() {
        super.onBreakbarBroken();
        again = false;
        closeLane();
    }

    private void cleanUp() {
        dome.close();
        closeLane();
    }

    @Override
    protected void onNobodyLeft() {
        cleanUp();
    }

    @Override
    protected void onReset() {
        cleanUp();
        chargeIn = CHARGE_PERIOD;
        quakeIn = QUAKE_PERIOD;
        domeIn = 0;
        again = false;
        doing = "";
        pauseFactor = 1;
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (isDeadOrDying()) cleanUp();
    }

    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        super.onRemoval(reason);
        if (dome != null) cleanUp();
    }
}
