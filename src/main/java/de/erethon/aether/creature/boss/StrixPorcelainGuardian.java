package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.kyori.adventure.key.Key;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static de.erethon.aether.creature.boss.StrixPorcelainMoves.*;

/**
 * A large figure that stands in a niche of the wall until somebody wakes it. In the fight it loses a piece twice, and
 * is lighter and faster without it. Dying, it throws its shards around itself. If nobody has placed it for a fight, it
 * wakes by itself.
 */
public abstract class StrixPorcelainGuardian extends StrixPorcelain implements StrixGuardian {

    private static final Key WAKES = Key.key("block.grindstone.use");
    private static final NamespacedKey LIGHTER = new NamespacedKey("aether", "strix_lighter");

    /** Share of its health at which each piece breaks off. */
    private static final double[] PIECES = {0.66, 0.33};
    /** How much faster it is after every piece, in walking and between its attacks. */
    private static final double FASTER = 1.15;
    private static final double POSTURE = 0.14;

    private static final int FREE_AT = 40;
    private static final int WAKES_ALONE = 40;
    private static final int ACTIVE_TICKS = 20;
    /** It leaves the niche first, or somebody in front of it could keep it in there. */
    private static final double STEPS_OUT = 5;
    private static final int STEPS_OUT_TICKS = 60;

    /** Of a body, in blocks. From two on, creatures miss the points of their paths and stop too early. */
    static final float WIDEST = 1.95f;

    static final int SHATTERS_AT = 30;
    /** It has frozen before that, which is warning enough. */
    private static final int BURST_WARNING = 20;
    private static final double BURST_RADIUS = 5;
    private static final double BURST_DAMAGE = 0.25;
    private static final double BURST_PUSH = 0.7;

    /** The hall is round, with a radius of 22. */
    private static final double LEASH = 18;
    /** From a niche on one side to one on the other. */
    private static final double FAR_WALL = 60;
    /** In a niche everything else is much closer. */
    private static final double OPEN = 12;
    private static final double REACH_UP = 3;
    private static final int LOOKS_FOR_PARTNERS = 20;
    /** Two of the same hall stand at most that far apart, and the next hall is above it. */
    private static final double SAME_HALL = 50;
    private static final double SAME_FLOOR = 8;

    private boolean awake;
    private boolean waking;
    private int waited;
    /** From its niche into the hall, or null if it does not stand in one. */
    private @Nullable Vector out;
    /** Pieces it has lost. */
    private int lost;
    private @Nullable StrixPorcelainPace pace;
    private List<StrixPorcelainGuardian> partners = List.of();
    private List<Player> fighters = List.of();

    protected StrixPorcelainGuardian(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    protected StrixPorcelainGuardian(NPCData data, World world, Integer overrideLevel, BossForm form) {
        super(data, world, overrideLevel, form);
        phaseThresholds = PIECES;
        postureShare = POSTURE;
    }

    @Override
    int shattersAt() {
        return SHATTERS_AT;
    }

    // -- The figure in the wall

    @Override
    public void addToWorld() {
        super.addToWorld();
        stand();
        strikePose();
    }

    private boolean isPlaced() {
        return isEncounterMob();
    }

    private void stand() {
        awake = false;
        waited = 0;
        standBy();
        getBukkitEntity().setInvulnerable(true);
        getModel().getAnimationComponent().playAnimation("statue", true, 0);
        out = isPlaced() ? wayOut() : null;
        if (out != null) face(out);
    }

    /** @return the way from its niche to the opposite wall, or null if it stands in the open or in a small room */
    private @Nullable Vector wayOut() {
        Location eyes = getBukkitEntity().getLocation().add(0, 1.5, 0);
        Vector best = null;
        for (int side = 0; side < 8; side++) {
            Vector way = new Vector(1, 0, 0).rotateAroundY(side * Math.PI / 4);
            RayTraceResult wall = eyes.getWorld().rayTraceBlocks(eyes, way, FAR_WALL, FluidCollisionMode.NEVER, true);
            if (wall == null) return null;
            way.multiply(wall.getHitPosition().distance(eyes.toVector()));
            if (best == null || way.length() > best.length()) best = way;
        }
        return best.length() < OPEN ? null : best;
    }

    @Override
    public void wake() {
        if (awake || isDeadOrDying() || isRemoved()) return;
        awake = true;
        waking = true;
        stayActive();
        // Whoever has placed it may have moved it since.
        out = isPlaced() ? wayOut() : null;
        Location middle = getBukkitEntity().getLocation();
        guard(out == null ? middle : middle.add(out.clone().multiply(0.5)), LEASH);
        // The pose of the figure is its first frame.
        playScene("wake", FREE_AT, 0);
        sound(WAKES, 2, 0.5f);
        sound(CRACK, 2, 0.6f);
        StrixPorcelainShards.dust(getBukkitLivingEntity(), chest(), 30, 0.8);
    }

    private void step() {
        waking = false;
        getBukkitEntity().setInvulnerable(data.isInvulnerable());
        // The rest of the animation is only standing, and walking must not have to wait for that.
        gesture("idle", 0);
        // Whoever hosts the fight of the owl shows her health, but not that of her figures.
        setupBossBar(data.getDisplayName());
        if (out != null) goTo(getBukkitEntity().getLocation().add(out.clone().normalize().multiply(STEPS_OUT)), STEPS_OUT_TICKS);
    }

    @Override
    public boolean awake() {
        return awake;
    }

    @Override
    public boolean fights() {
        return awake && !isRemoved();
    }

    @Override
    public boolean isBarShown() {
        return awake && !waking;
    }

    @Override
    public boolean isPushable() {
        return awake && super.isPushable();
    }

    @Override
    public void tick() {
        super.tick();
        if (awake) stayActive();
        if (!awake && !isRemoved()) setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
    }

    /**
     * The server lets creatures far away from all players rest, and from one wall of the hall to the other is far enough
     * for that. It would freeze in the middle of waking up.
     */
    private void stayActive() {
        activatedTick = MinecraftServer.currentTick + ACTIVE_TICKS;
    }

    @Override
    protected void onReset() {
        lost = 0;
        lighten();
        showBones(name -> name.startsWith("break"));
        // Whoever has placed it decides when it wakes, and it must not fall asleep again by itself.
        if (!awake || !isPlaced()) stand();
    }

    @Override
    public boolean rehearse(@NotNull String part) {
        if (!part.equals("wake")) return super.rehearse(part);
        wake();
        return true;
    }

    // -- The fight

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        this.fighters = fighters;
        if (!awake) {
            if (!isPlaced() && ++waited >= WAKES_ALONE) wake();
            return;
        }
        if (waking && !isInScene()) step();
        super.onFight(fighters);
        if (tickCount % LOOKS_FOR_PARTNERS == 0) partners = partners();
        if (isAttacking()) return;
        pace = null;
        StrixPorcelainPace own = StrixPorcelainPace.of(form().moves(), now());
        // Asked again in every tick, until there is room for a hit.
        if (isFree() && partners.stream().anyMatch(partner -> partner.isInTheWay(own))) holdBack(2);
    }

    final @NotNull List<Player> opponents() {
        return fighters;
    }

    private long now() {
        return getBukkitEntity().getWorld().getGameTime();
    }

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        if (frame == 0) {
            StrixPorcelainPace hits = StrixPorcelainPace.of(move);
            pace = hits == null ? null : hits.at(now());
        }
        if (move.animation().equals("break") && frame == BREAKS_AT) losePieces();
    }

    private boolean isInTheWay(StrixPorcelainPace other) {
        if (isRemoved()) return false;
        // Between choosing a move and its first frame nobody knows yet when it hits.
        if (pace == null) return isAttacking() && !isDeadOrDying() && !isBreaking();
        return pace.clashes(other);
    }

    private boolean isBreaking() {
        return lost < getCurrentPhase();
    }

    /** The others who fight in the same hall. */
    private List<StrixPorcelainGuardian> partners() {
        return getBukkitEntity().getNearbyEntities(SAME_HALL, SAME_FLOOR, SAME_HALL).stream().map(StrixPorcelainGuardian::guardian)
                .filter(other -> other != null && other != this && other.awake).toList();
    }

    private static @Nullable StrixPorcelainGuardian guardian(Entity entity) {
        return ((CraftEntity) entity).getHandle() instanceof StrixPorcelainGuardian guardian ? guardian : null;
    }

    @Override
    protected void onPhaseStart(int phase) {
        super.onPhaseStart(phase);
        lighten();
        pace = null;
        // Kneeling, it does not get up only to lose something.
        if (isBreakbarBroken()) losePieces();
        else begin("break", 2);
    }

    @Override
    protected void onBreakbarBroken() {
        super.onBreakbarBroken();
        pace = null;
        losePieces();
        sound(CRACK, 2, 0.7f);
    }

    private void losePieces() {
        if (lost >= getCurrentPhase()) return;
        lost = getCurrentPhase();
        hideBones(name -> isLost(name, lost));
        sound(SHATTER, 2, 0.8f);
        sound(CRACK, 2, 0.8f);
        StrixPorcelainShards.burst(getBukkitLivingEntity(), chest(), getY(), 0.6 * size());
    }

    /** Only its feet and its patience. Its attacks stay as everybody has learned them. */
    private void lighten() {
        double factor = Math.pow(FASTER, getCurrentPhase());
        pauseFactor = 1 / factor;
        AttributeInstance speed = getBukkitLivingEntity().getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(LIGHTER);
        if (factor > 1) speed.addTransientModifier(new AttributeModifier(LIGHTER, factor - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    // -- The end

    @Override
    public void die(DamageSource damageSource) {
        if (isRemoved() || dead) return;
        super.die(damageSource);
        if (!dead) return;
        pace = new StrixPorcelainPace(0, 0).at(now() + SHATTERS_AT + 1);
        partners().forEach(partner -> partner.flinch(pace));
    }

    /** It was about to strike while the shards of the other one fly, and lets that be. */
    private void flinch(StrixPorcelainPace shards) {
        if (!isAttacking() || pace == null || !pace.clashes(shards)) return;
        holdBack(StrixPorcelainPace.APART);
        halt();
        gesture("idle", 6);
    }

    @Override
    protected void tickDeath() {
        super.tickDeath();
        if (deathTime != SHATTERS_AT + 1 - BURST_WARNING) return;
        Telegraph.circle(getBukkitEntity().getLocation(), BURST_RADIUS).by(getBukkitLivingEntity()).onlyFor(this::showsMarksTo)
                .style(TelegraphStyle.STEEL).charge(BURST_WARNING).show();
    }

    @Override
    void onShatter(@NotNull Location place) {
        for (Player player : fighters) {
            if (!player.isValid() || player.getWorld() != place.getWorld() || Math.abs(player.getY() - place.getY()) > REACH_UP) continue;
            if (Strike.circle(0, BURST_RADIUS, 0, 0).hits(player.getX() - place.getX(), player.getZ() - place.getZ())) hurt(player, BURST_DAMAGE, BURST_PUSH);
        }
    }
}
