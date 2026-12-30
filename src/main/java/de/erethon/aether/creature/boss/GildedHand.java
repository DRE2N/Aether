package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.ModelledMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.creature.boss.GildedMoves.HandMove;
import de.erethon.aether.creature.boss.GildedMoves.Side;
import de.erethon.papyrus.CraftPDamageType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * One of the great hands of the Gilded. It always stands on the ground right below itself, and its animations lift it.
 * What it does is up to {@link GildedHands}. While it is stuck everybody can strike it: he feels it, and its thread wears.
 */
public class GildedHand extends ModelledMob {

    /** Where the hand is and whom it hits, for every frame of a move. */
    interface Act {
        void tick(int frame);
    }

    private static final int FADE_TICKS = 4;
    /** Palm above the ground, for the thread: as measured in the models (check.mjs of the model workshop). */
    private static final double HIGH = 6;
    private static final double LOW = 1;
    private static final double RESTING = 2.4;
    private static final int DROPS = 4;

    private @Nullable GildedHands owner;
    private Side side = Side.RIGHT;
    private @Nullable Tether thread;
    private @Nullable Vec3 place;
    private @Nullable HandMove move;
    private @Nullable Act act;
    private int frame;
    private String rest = "idle";
    private double palm = RESTING;
    private double wear;
    private boolean cut;
    private boolean hasty;
    private double ahead;
    private boolean hurting;
    /** Ticks until it is gone, or 0 as long as the fight goes on. */
    private int leaves;

    protected GildedHand(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public GildedHand(NPCData data, World world) {
        this(data, world, null);
    }

    public GildedHand(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        clearAllAIGoals();
        setNoGravity(true);
        noPhysics = true;
        place = position();
        // Its blows have to fit the frames of its model.
        getModel().setTickedByOwner(true);
        getModel().setIntangible(true);
    }

    void belongsTo(@NotNull GildedHands owner, @NotNull Side side, @NotNull Tether thread) {
        this.owner = owner;
        this.side = side;
        this.thread = thread;
    }

    @NotNull Side side() {
        return side;
    }

    @Nullable Tether thread() {
        return thread;
    }

    // -- What it does

    void begin(@NotNull HandMove move, int fade, @NotNull Act act) {
        this.move = move;
        this.act = act;
        frame = 0;
        ahead = 0;
        getModel().getAnimationComponent().playAnimation(move.animation(), false, fade);
        getModel().setIntangible(!isOpen());
    }

    /** It stops what it is doing and goes back to his side. */
    void rest() {
        move = null;
        act = null;
        getModel().setIntangible(true);
        getModel().getAnimationComponent().playAnimation(cut ? "cut" : rest, true, FADE_TICKS);
    }

    /** @param pose "hover" or "idle", for whenever it has nothing else to do */
    void restsIn(@NotNull String pose) {
        rest = pose;
        if (move == null) rest();
    }

    boolean isFree() {
        return move == null && !cut && !isRemoved();
    }

    /** Whether it only has to get back to his side, so that it can show something on its way. */
    boolean isReturning() {
        return !cut && move != null && move.isStrike() && frame >= move.back();
    }

    /** Whether it is about to strike. */
    boolean threatens() {
        return move != null && shown() < move.lands();
    }

    boolean isStriking() {
        return move != null && move.isStrike();
    }

    /** Whether it is stuck, so that it can be hurt. */
    boolean isOpen() {
        return !cut && move != null && move.isOpenAt(shown());
    }

    /** The frame of its model that everybody sees right now. */
    private int shown() {
        return Math.max(0, frame - 1);
    }

    boolean isDoing(@NotNull HandMove other) {
        return move == other;
    }

    // -- Its thread

    boolean isCut() {
        return cut;
    }

    /** From 0 to 1, where the thread snaps. */
    double wear() {
        return wear;
    }

    /** @return whether that was too much for the thread */
    boolean wear(double share) {
        wear = Math.min(1, wear + share);
        return wear >= 1;
    }

    /** It drops where it is and stays there. */
    void cut() {
        wear = 1;
        cut = true;
        hasty = false;
        if (thread != null) thread.snap();
        begin(GildedMoves.HAND_FALL, 2, frame -> { });
    }

    void mend(@NotNull Tether thread) {
        this.thread = thread;
        cut = false;
        renew();
    }

    void renew() {
        wear = 0;
        hasty = false;
    }

    /** The gold only has one hand left to lead. */
    void hurry() {
        hasty = true;
    }

    /** How high its palm is, which its animation knows better than its place. */
    double palm() {
        return palm;
    }

    // -- Where it is

    void glide(@NotNull Location goal, int ticks) {
        double part = 1.0 / Math.max(1, ticks);
        place = place.add((goal.getX() - place.x) * part, goal.getY() - place.y, (goal.getZ() - place.z) * part);
    }

    /** @param most blocks in this tick */
    void follow(@NotNull Location goal, double most) {
        double away = Math.hypot(goal.getX() - place.x, goal.getZ() - place.z), part = away <= most ? 1 : most / away;
        place = new Vec3(place.x + (goal.getX() - place.x) * part, goal.getY(), place.z + (goal.getZ() - place.z) * part);
    }

    void face(@NotNull Vector way, float most) {
        if (Math.hypot(way.getX(), way.getZ()) < 0.01) return;
        float yaw = Mth.approachDegrees(getYRot(), (float) Math.toDegrees(Math.atan2(-way.getX(), way.getZ())), most);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    @NotNull Location place() {
        return new Location(getBukkitEntity().getWorld(), place.x, place.y, place.z);
    }

    // -- The rest

    /** The fight is over and it falls to the ground. */
    void leave(int ticks) {
        leaves = ticks;
        if (thread != null) thread.snap();
        if (!cut) cut();
    }

    @Override
    public void tick() {
        // Nothing but the fight moves it.
        setDeltaMovement(0, 0, 0);
        super.tick();
        if (isDeadOrDying() || isRemoved() || place == null) return;
        if (leaves > 0 ? --leaves == 0 : owner != null && owner.isOver()) {
            remove(RemovalReason.DISCARDED);
            return;
        }
        step();
        if (hasty && move != null && (ahead += GildedMoves.HASTE) >= 1) {
            ahead--;
            // One more frame of the model, and what belongs to it.
            getModel().getAnimationComponent().tick();
            step();
        }
        if (isRemoved()) return;
        setPos(place);
        getModel().setIntangible(!isOpen());
        double goal = move == null ? cut ? LOW : resting() : height(move);
        palm += (goal - palm) * (goal < palm ? 0.5 : 0.2);
    }

    private void step() {
        if (move == null) {
            if (owner != null && !cut) owner.toRest(this);
            return;
        }
        HandMove current = move;
        int now = frame++;
        act.tick(now);
        if (move == current && now >= current.ticks()) rest();
    }

    private double resting() {
        return rest.equals("hover") ? HIGH : RESTING;
    }

    private double height(HandMove current) {
        if (cut) return LOW;
        if (current == GildedMoves.HAND_STAGGER) return frame < current.back() ? LOW : RESTING;
        if (!current.isStrike() || frame >= current.back()) return resting();
        if (current == GildedMoves.SWEEP || frame >= current.lands() - DROPS) return LOW;
        return current == GildedMoves.CLAP ? RESTING : HIGH;
    }

    /** Its own health stays full, because it is the thread that breaks. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        if (hurting || owner == null) return super.hurtServer(level, source, amount, type);
        if (!isOpen() || source.getEntity() == null) return false;
        boolean hurt;
        double lost;
        hurting = true;
        try {
            hurt = super.hurtServer(level, source, amount, type);
            lost = getMaxHealth() - getHealth();
        } finally {
            hurting = false;
            setHealth(getMaxHealth());
        }
        if (lost > 0) owner.onHurt(this, source, lost);
        return hurt;
    }

    @Override
    public void setHealth(float health) {
        super.setHealth(hurting ? Math.max(1, health) : health);
    }

    /** It would float above the ground while the hand is high up. */
    @Override
    protected boolean hasNameplate() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        super.onRemoval(reason);
        if (thread != null) thread.close();
    }
}
