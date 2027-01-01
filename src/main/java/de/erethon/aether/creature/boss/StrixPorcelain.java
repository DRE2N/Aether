package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.StrixSettings;
import de.erethon.aether.creature.NPCData;
import de.erethon.papyrus.CraftPDamageType;
import net.kyori.adventure.key.Key;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What the porcelain figures of Strix have in common: they sound hollow, they stay where they belong, and in the end
 * they freeze, crack and shatter.
 */
public abstract class StrixPorcelain extends ActionBoss {

    static final Key RING = Key.key("block.decorated_pot.hit");
    static final Key CHIME = Key.key("block.amethyst_block.hit");
    static final Key CRACK = Key.key("entity.iron_golem.damage");
    static final Key CLINK = Key.key("block.glass.break");
    static final Key SHATTER = Key.key("block.decorated_pot.shatter");

    /** Quick hits would ring like an alarm. */
    private static final int RING_GAP = 4;
    private static final int CRACK_GAP = 6;
    /** It goes back only that far, so that it is not away from the fight for longer than necessary. */
    private static final double BACK = 6;
    private static final int BACK_TICKS = 100;
    /** After that it can be led away again. */
    private static final int STAYS = 160;
    /** Its feet stop a little before the place they are sent to. */
    private static final double THERE = 2;

    private @Nullable Location middle;
    private double leash;
    /** Whoever comes out of a niche in the wall is not running away. */
    private boolean inside;
    private int stay;
    private @Nullable Location goal;
    private int goalUntil;
    private int ringsAt;

    protected StrixPorcelain(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    protected StrixPorcelain(NPCData data, World world, Integer overrideLevel, BossForm form) {
        super(data, world, overrideLevel, form);
    }

    /** Frame of the animation of its death in which it falls to pieces. */
    abstract int shattersAt();

    /** However hard it strikes, nobody at full health falls to a single hit. */
    @Override
    protected double strength(double share) {
        return damageFactor() <= 0 ? share : Math.min(StrixSettings.Finale.MOST / damageFactor(), share);
    }

    /** It falls to pieces. The body is still there. */
    void onShatter(@NotNull Location place) {
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        guard(getBukkitEntity().getLocation(), sight);
    }

    /** Takes the first pose of its animation before anybody sees it. Some parts of the models are only hidden by that. */
    final void strikePose() {
        getModel().getAnimationComponent().tick();
    }

    /**
     * It goes back when a fight leads it farther than that from this place, and waits there while there is nobody to fight.
     *
     * @param leash in blocks
     */
    void guard(@NotNull Location middle, double leash) {
        this.middle = middle.clone();
        this.leash = leash;
        inside = false;
    }

    final @NotNull Location middle() {
        return middle.clone();
    }

    /** Whether it can decide by itself what to do next. */
    final boolean isFree() {
        return !isAttacking() && !isInScene() && !isBreakbarBroken();
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        if (stay > 0) stay--;
        arrive();
        double away = away(middle);
        if (away <= leash) {
            inside = true;
            return;
        }
        if (!inside || stay > 0 || !isFree()) return;
        stay = BACK_TICKS + STAYS;
        Vector way = getBukkitEntity().getLocation().toVector().subtract(middle.toVector()).setY(0).normalize();
        goTo(middle().add(way.multiply(Math.min(BACK, leash / 2))), BACK_TICKS);
    }

    /** It goes there before it attacks again, but gives up after that many ticks. */
    final void goTo(@NotNull Location goal, int ticks) {
        this.goal = goal.clone();
        goalUntil = tickCount + ticks;
        // It never comes so far that it would be put there.
        walkTo(goal, ticks + 1, () -> { });
    }

    private void arrive() {
        if (goal == null || !isFree() || away(goal) > THERE && tickCount < goalUntil) return;
        goal = null;
        walkTo(getBukkitEntity().getLocation(), 1, () -> { });
    }

    @Override
    protected void onNobodyLeft() {
        if (isInScene()) return;
        if (isAttacking()) holdBack(0);
        if (away(middle) > 1) stroll(middle, form().speed());
        else getNavigation().stop();
    }

    private double away(Location place) {
        return Math.hypot(getX() - place.getX(), getZ() - place.getZ());
    }

    final void face(@NotNull Vector way) {
        float yaw = (float) Math.toDegrees(Math.atan2(-way.getX(), way.getZ()));
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    /** A dash ends in the frame in which the feet stand still. */
    final void halt() {
        setDeltaMovement(0, getDeltaMovement().y, 0);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        boolean hurt = super.hurtServer(level, source, amount, type);
        if (hurt && !isDeadOrDying() && tickCount >= ringsAt) {
            ringsAt = tickCount + RING_GAP;
            sound(RING, 1.1f, 0.6f + 0.2f * random.nextFloat());
            sound(CHIME, 0.7f, 0.5f);
        }
        return hurt;
    }

    /** Nobody shoves it, or it would strike beside its mark on the ground. */
    @Override
    public boolean isPushable() {
        return !isAttacking() && super.isPushable();
    }

    /** Longer than for others, as the body stands there until it shatters. The model shows a frame one tick later. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime <= shattersAt()) {
            if (deathTime % CRACK_GAP == 1) crack((float) deathTime / shattersAt());
            return;
        }
        if (isRemoved()) return;
        shatter();
        remove(RemovalReason.KILLED, EntityRemoveEvent.Cause.DEATH);
    }

    private void crack(float part) {
        sound(CRACK, 1.2f, 0.9f + 0.6f * part);
        StrixPorcelainShards.dust(getBukkitLivingEntity(), chest(), 6 + Math.round(10 * part), 0.5);
    }

    private void shatter() {
        Location place = getBukkitEntity().getLocation();
        sound(SHATTER, 2.5f, 0.6f);
        sound(CLINK, 2, 0.7f);
        StrixPorcelainShards.burst(getBukkitLivingEntity(), chest(), place.getY(), size());
        onShatter(place);
        getModel().removeModel();
    }

    final @NotNull Location chest() {
        return getBukkitEntity().getLocation().add(0, getBbHeight() * 0.6, 0);
    }
}
