package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.aether.creature.ModelledMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.hecate.Hecate;
import de.erethon.hecate.ui.BossHealthBar;
import de.erethon.hecate.ui.EntityStatusDisplay;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Base class for Aether boss encounter
 *
 * Provides:
 *   - Phase system driven by HP thresholds
 *   - Defiance (breakbar) mechanic for crowd-control interaction
 *   - Boss bar and optional defiance bar displayed to all participants
 *   - Arena boundary enforcement
 *   - Enrage timer
 *   - Mechanic scheduling helpers
 *   - Broadcast utilities (messages and titles)
 *
 * Subclasses should call the setup helpers (setupBossBar, setArena, setEnrageTimer,
 * phaseThresholds) during their constructor or onLoad, and then override the hook
 * methods to implement fight logic.
 */
public abstract class AbstractAetherBoss extends ModelledMob {

    // ── Phase ─────────────────────────────────────────────────────────────────

    private int currentPhase = 0;
    /**
     * HP fraction thresholds that advance the phase counter, in descending order.
     * Example: {0.75, 0.50, 0.25} triggers phases 1, 2, 3 at those HP percentages.
     */
    protected double[] phaseThresholds = {};

    // ── Defiance bar ──────────────────────────────────────────────────────────

    private double breakbarMax = 100.0;
    private double breakbarDamage = 0.0;
    private boolean breakbarBroken = false;
    private int breakbarBrokenTicksLeft = 0;
    /** How many ticks the boss remains in the Broken state before recovering. */
    protected int breakbarBrokenDuration = 100; // 5 s
    /** Incoming damage multiplier while the defiance bar is broken. */
    protected double breakbarDamageBuff = 1.5;
    private boolean defianceShown;

    // ── HP boss bar ───────────────────────────────────────────────────────────

    private BossHealthBar bossBar;
    private Component barName;
    private Component shownName;
    private final Set<Player> bossBarViewers = new HashSet<>();
    private static final int BOSSBAR_SYNC_INTERVAL = 10; // ticks

    // ── Arena ─────────────────────────────────────────────────────────────────

    private Location arenaCenter;
    private double arenaRadiusSq;
    private boolean arenaEnabled = false;
    private static final int ARENA_CHECK_INTERVAL = 20; // ticks

    // ── Enrage ────────────────────────────────────────────────────────────────

    private int enrageAfterTicks = -1;
    private boolean enraged = false;

    // ── Internal tick counter ─────────────────────────────────────────────────

    private int bossTick = 0;

    // ── Scheduled mechanics ───────────────────────────────────────────────────

    private final List<BukkitTask> scheduledTasks = new ArrayList<>();
    /** Areas on the ground whose mechanic has not fired yet. */
    private final Map<BukkitTask, Telegraph> telegraphs = new HashMap<>();

    // ── Constructors ──────────────────────────────────────────────────────────

    protected AbstractAetherBoss(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    protected AbstractAetherBoss(NPCData data, World world) {
        this(data, world, null);
    }

    protected AbstractAetherBoss(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
    }

    // ── Lifecycle ──────────────────────────────────────────────────────────────

    @Override
    public void tick() {
        super.tick();
        bossTick++;

        if (isDeadOrDying()) return;

        checkPhaseTransition();
        checkEnrage();
        tickBreakbar();

        if (bossTick % BOSSBAR_SYNC_INTERVAL == 0) {
            syncBossBars();
        }
        if (arenaEnabled && bossTick % ARENA_CHECK_INTERVAL == 0) {
            checkArenaBoundary();
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        float finalAmount = breakbarBroken ? amount * (float) breakbarDamageBuff : amount;
        return super.hurtServer(level, source, finalAmount, type);
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        teardown();
    }

    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        super.onRemoval(reason);
        teardown();
    }

    private void teardown() {
        scheduledTasks.forEach(BukkitTask::cancel);
        scheduledTasks.clear();
        telegraphs.values().forEach(Telegraph::close);
        telegraphs.clear();
        hideBossBar();
    }

    // ── Phase system ──────────────────────────────────────────────────────────

    private void checkPhaseTransition() {
        if (currentPhase >= phaseThresholds.length) return;
        double hpFraction = getHealth() / getMaxHealth();
        if (hpFraction <= phaseThresholds[currentPhase]) {
            currentPhase++;
            onPhaseStart(currentPhase);
        }
    }

    /** Returns the current phase index (0 = pre-first threshold, 1+ after each crossing). */
    protected int getCurrentPhase() {
        return currentPhase;
    }

    /**
     * Called when the boss crosses a phase threshold.
     * @param phase 1-based phase index, matches the threshold that was crossed.
     */
    protected void onPhaseStart(int phase) {}

    // ── Defiance / Breakbar ───────────────────────────────────────────────────

    /**
     * Applies crowd-control damage to the defiance bar.
     * When the bar fills, the boss is Broken: it takes bonus damage and triggers
     * {@link #onBreakbarBroken()} until it recovers after {@link #breakbarBrokenDuration} ticks.
     */
    public void damageBreakbar(double amount) {
        if (breakbarBroken) return;
        breakbarDamage = Math.min(breakbarDamage + amount, breakbarMax);
        if (breakbarDamage >= breakbarMax) {
            breakBreakbar();
        }
        syncDefianceBar();
    }

    /** Takes back some of the pressure, for bosses that catch themselves when nobody keeps hitting them. */
    protected void recoverBreakbar(double amount) {
        if (!breakbarBroken) breakbarDamage = Math.max(0, breakbarDamage - amount);
    }

    /** Applies a changed {@link #breakbarBrokenDuration} to a boss that has just been broken. */
    protected void restartBrokenTime() {
        breakbarBrokenTicksLeft = breakbarBrokenDuration;
    }

    /** Gets up at once if it is broken. */
    protected void recoverFromBreak() {
        if (!breakbarBroken) return;
        breakbarBroken = false;
        breakbarDamage = 0;
        syncDefianceBar();
    }

    /** For testing. The part begins at once, without {@link #onPhaseStart}. */
    protected final void skipToPhase(int phase) {
        currentPhase = phase;
        setHealth((float) Math.min(getHealth(), getMaxHealth() * (phase == 0 ? 1 : phaseThresholds[phase - 1])));
    }

    /** Back to the first phase, as if nobody had fought it yet. */
    protected void resetFight() {
        currentPhase = 0;
        breakbarBroken = false;
        breakbarDamage = 0;
        syncDefianceBar();
    }

    /** Breaks it at once, no matter how much of its bar is left. */
    protected final void breakBreakbar() {
        breakbarBroken = true;
        breakbarBrokenTicksLeft = breakbarBrokenDuration;
        onBreakbarBroken();
    }

    private void tickBreakbar() {
        if (!breakbarBroken) return;
        breakbarBrokenTicksLeft--;
        if (breakbarBrokenTicksLeft <= 0) {
            breakbarBroken = false;
            breakbarDamage = 0.0;
            syncDefianceBar();
            onBreakbarRecovered();
        }
    }

    protected void setBreakbarMax(double max) {
        this.breakbarMax = max;
    }

    public boolean isBreakbarBroken() {
        return breakbarBroken;
    }

    /** Returns defiance bar fill as a fraction [0, 1]. */
    public double getBreakbarProgress() {
        return breakbarDamage / breakbarMax;
    }

    /** Called when the defiance bar is fully depleted and the boss is Broken. */
    protected void onBreakbarBroken() {}

    /** Called when the Broken state expires and the defiance bar resets. */
    protected void onBreakbarRecovered() {}

    // ── Boss bar display ──────────────────────────────────────────────────────

    /** Creates and enables the HP boss bar shown to all fight participants. Call this during construction. */
    protected void setupBossBar(Component name) {
        hideBossBar();
        barName = name;
        shownName = name;
        bossBar = new BossHealthBar(name);
    }

    /** What stands above its health. It can change during the fight. */
    public Component barName() {
        return barName;
    }

    /** How full its health looks, from 0 to 1. A boss can have several bars, one after the other. */
    public double barShare() {
        return Math.clamp(getHealth() / getMaxHealth(), 0, 1);
    }

    /** Whether its health can be seen right now. */
    public boolean isBarShown() {
        return true;
    }

    /** Shows below the health, on the nameplate and at the top of the screen, how far the boss is from being broken. */
    protected void showDefianceBar() {
        defianceShown = true;
    }

    private void syncBossBars() {
        if (bossBar != null && (!isBarShown() || !barName().equals(shownName))) {
            bossBarViewers.forEach(bossBar::hide);
            bossBarViewers.clear();
            if (!barName().equals(shownName)) {
                shownName = barName();
                bossBar = new BossHealthBar(shownName);
            }
        }
        if (bossBar != null && isBarShown()) {
            bossBar.update(barShare(), breakbarBroken, defianceShown ? breakbarShare() : BossHealthBar.NOTHING_TO_BREAK);
            bossBar.effects(getBukkitLivingEntity().getEffects());
            for (Player player : getDamageParticipants()) {
                bossBar.show(player);
                bossBarViewers.add(player);
            }
        }
        syncDefianceBar();
    }

    /** Takes the bar away for good, for bosses whose health somebody else shows. */
    protected void hideBossBar() {
        if (bossBar == null) return;
        bossBarViewers.forEach(bossBar::hide);
        bossBarViewers.clear();
        bossBar = null;
    }

    /** How much is left to break, or how long it stays broken, or below 0 if it cannot be broken right now. */
    public double breakbarShare() {
        return breakbarBroken ? (double) breakbarBrokenTicksLeft / breakbarBrokenDuration : 1 - getBreakbarProgress();
    }

    private void syncDefianceBar() {
        if (!defianceShown) return;
        EntityStatusDisplay nameplate = Hecate.getInstance().getStatusDisplayManager().getStatusDisplay(getBukkitLivingEntity());
        if (nameplate == null) return;
        double share = breakbarShare();
        if (share >= 0) nameplate.showBreakbar(share, breakbarBroken);
        else nameplate.hideBreakbar();
    }

    // ── Arena boundary ────────────────────────────────────────────────────────

    /**
     * Enables arena boundary enforcement.
     * Players who stray beyond {@code radius} blocks from {@code center} trigger
     * {@link #onPlayerLeftArena(Player)}.
     */
    protected void setArena(Location center, double radius) {
        this.arenaCenter = center;
        this.arenaRadiusSq = radius * radius;
        this.arenaEnabled = true;
    }

    protected boolean isInArena(Location location) {
        if (arenaCenter == null) return true;
        return location.distanceSquared(arenaCenter) <= arenaRadiusSq;
    }

    private void checkArenaBoundary() {
        if (arenaCenter == null) return;
        for (Player player : getDamageParticipants()) {
            if (player.isOnline() && !isInArena(player.getLocation())) {
                onPlayerLeftArena(player);
            }
        }
    }

    /**
     * Called when a participant leaves the arena boundary.
     * Default: teleport back to arena center. Override for custom behavior
     * (e.g., send a warning, deal fall damage, instakill).
     */
    protected void onPlayerLeftArena(Player player) {
        player.teleport(arenaCenter);
    }

    // ── Enrage ────────────────────────────────────────────────────────────────

    /**
     * Sets an enrage timer. After {@code ticks} boss ticks have elapsed,
     * {@link #onEnrage()} is called once.
     */
    protected void setEnrageTimer(int ticks) {
        this.enrageAfterTicks = ticks;
    }

    public boolean isEnraged() {
        return enraged;
    }

    private void checkEnrage() {
        if (enraged || enrageAfterTicks < 0) return;
        if (bossTick >= enrageAfterTicks) {
            enraged = true;
            onEnrage();
        }
    }

    /** Called once when the enrage timer expires. */
    protected void onEnrage() {}

    // ── Announcements ─────────────────────────────────────────────────────────

    /** Sends a chat message to every player who has participated in this fight. */
    protected void announceToParticipants(Component message) {
        for (Player player : getDamageParticipants()) {
            player.sendMessage(message);
        }
    }

    /** Shows a title + subtitle to all participants with the default GW2-style timing. */
    protected void broadcastTitle(Component title, Component subtitle) {
        broadcastTitle(title, subtitle, 10, 70, 20);
    }

    protected void broadcastTitle(Component title, Component subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks) {
        Title t = Title.title(title, subtitle, Title.Times.times(
                Duration.ofMillis(fadeInTicks * 50L),
                Duration.ofMillis(stayTicks * 50L),
                Duration.ofMillis(fadeOutTicks * 50L)));
        for (Player player : getDamageParticipants()) {
            player.showTitle(t);
        }
    }

    // ── Mechanic scheduling ───────────────────────────────────────────────────

    /**
     * Schedules a one-shot mechanic that auto-cancels if the boss dies before it fires.
     * Returned task is tracked and cancelled on boss death/removal.
     */
    protected BukkitTask scheduleMechanic(int delayTicks, Runnable mechanic) {
        BukkitTask task = Bukkit.getScheduler().runTaskLater(Aether.getInstance(), () -> {
            if (!isDeadOrDying()) mechanic.run();
        }, delayTicks);
        scheduledTasks.add(task);
        return task;
    }

    /**
     * Schedules a repeating mechanic that auto-cancels if the boss dies.
     * Returned task is tracked and cancelled on boss death/removal.
     */
    protected BukkitTask scheduleMechanicRepeating(int delayTicks, int intervalTicks, Runnable mechanic) {
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(Aether.getInstance(), () -> {
            if (!isDeadOrDying()) mechanic.run();
        }, delayTicks, intervalTicks);
        scheduledTasks.add(task);
        return task;
    }

    /** Cancels and removes a previously scheduled mechanic task. */
    protected void cancelMechanic(BukkitTask task) {
        task.cancel();
        scheduledTasks.remove(task);
        Telegraph telegraph = telegraphs.remove(task);
        if (telegraph != null) telegraph.close();
    }

    // ── Attack telegraphs ─────────────────────────────────────────────────────

    /** Who sees the marks of its attacks at all. Meant for bosses that only fight some of the players around them. */
    protected boolean showsMarksTo(Player player) {
        return true;
    }

    /** Width in blocks of the path a line telegraph marks. */
    private static final double TELEGRAPH_LINE_WIDTH = 1.5;

    /**
     * Marks a circle on the ground that fills up until {@code onActivate} fires.
     *
     * @param center       center of the circle
     * @param radius       radius in blocks
     * @param warningTicks how long to show the warning before activating
     * @param onActivate   mechanic to trigger when the telegraph expires
     */
    protected BukkitTask telegraphCircle(Location center, double radius, int warningTicks, Runnable onActivate) {
        return runTelegraph(Telegraph.circle(center, radius), warningTicks, onActivate);
    }

    /**
     * Marks a path (cleave / laser) that fills up from its start.
     */
    protected BukkitTask telegraphLine(Location from, Location to, int warningTicks, Runnable onActivate) {
        Vector direction = to.toVector().subtract(from.toVector()).setY(0);
        return runTelegraph(Telegraph.lane(from, direction, Math.max(0.5, direction.length()), TELEGRAPH_LINE_WIDTH),
                warningTicks, onActivate);
    }

    /**
     * Marks a cone in front of the boss.
     *
     * @param origin       tip of the cone (usually the boss location)
     * @param yaw          facing direction in Minecraft yaw degrees (0 = south)
     * @param length       cone reach in blocks
     * @param halfAngleDeg half-width of the cone in degrees (e.g. 30 for a 60° cone)
     */
    protected BukkitTask telegraphCone(Location origin, float yaw, double length, float halfAngleDeg, int warningTicks, Runnable onActivate) {
        double radians = Math.toRadians(yaw);
        Vector direction = new Vector(-Math.sin(radians), 0, Math.cos(radians));
        return runTelegraph(Telegraph.cone(origin, length, halfAngleDeg * 2, direction), warningTicks, onActivate);
    }

    /**
     * Marks a circle that closes in on {@code target} as the telegraph expires,
     * useful for telegraphing a targeted meteor or AoE drop.
     *
     * @param target       impact location
     * @param radius       radius of the marked area
     */
    protected BukkitTask telegraphPoint(Location target, double radius, int warningTicks, Runnable onActivate) {
        return runTelegraph(Telegraph.circle(target, radius).gather(), warningTicks, onActivate);
    }

    /**
     * Shows the telegraph and fires the mechanic when it is full. The telegraph disappears when the boss dies
     * or the task is cancelled before that.
     *
     * @param telegraph not shown yet, for example limited to some players with {@link Telegraph#onlyFor}
     */
    protected BukkitTask runTelegraph(Telegraph telegraph, int warningTicks, Runnable onActivate) {
        int ticks = Math.max(1, warningTicks);
        telegraph.by((LivingEntity) getBukkitEntity()).onlyFor(this::showsMarksTo).charge(ticks).show();
        BukkitTask[] holder = {null};
        holder[0] = Bukkit.getScheduler().runTaskLater(Aether.getInstance(), () -> {
            scheduledTasks.remove(holder[0]);
            telegraphs.remove(holder[0]);
            if (isDeadOrDying()) {
                telegraph.close();
            } else {
                onActivate.run();
            }
        }, ticks);
        scheduledTasks.add(holder[0]);
        telegraphs.put(holder[0], telegraph);
        return holder[0];
    }

    // ── Combat utilities ──────────────────────────────────────────────────────

    /**
     * Launches all participants within {@code radius} blocks away from {@code origin}.
     * A slight upward component is added so players visibly leave the ground.
     */
    protected void knockbackFromPoint(Location origin, double radius, double strength) {
        double radiusSq = radius * radius;
        for (Player player : getDamageParticipants()) {
            if (!player.isOnline()) continue;
            if (player.getLocation().distanceSquared(origin) > radiusSq) continue;
            Vector dir = player.getLocation().toVector().subtract(origin.toVector());
            if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 1, 0);
            else dir.normalize();
            dir.setY(Math.max(dir.getY(), 0.3));
            player.setVelocity(dir.multiply(strength));
        }
    }

    /**
     * Pulls all participants within {@code radius} blocks toward {@code origin}.
     * Horizontal only — does not fling players into the air.
     */
    protected void pullToPoint(Location origin, double radius, double strength) {
        double radiusSq = radius * radius;
        for (Player player : getDamageParticipants()) {
            if (!player.isOnline()) continue;
            if (player.getLocation().distanceSquared(origin) > radiusSq) continue;
            Vector dir = origin.toVector().subtract(player.getLocation().toVector());
            if (dir.lengthSquared() < 1e-4) continue;
            dir.setY(0).normalize().multiply(strength);
            player.setVelocity(dir);
        }
    }

    // ── Sound utilities ───────────────────────────────────────────────────────

    /** Plays a sound at each participant's own position so distance falloff doesn't apply. */
    protected void playSoundToParticipants(Sound sound, float volume, float pitch) {
        for (Player player : getDamageParticipants()) {
            if (player.isOnline()) {
                player.playSound(player.getLocation(), sound, volume, pitch);
            }
        }
    }

    /** Plays a sound emanating from the boss location, subject to normal falloff. */
    protected void playBossSound(Sound sound, float volume, float pitch) {
        getBukkitEntity().getWorld().playSound(getBukkitEntity().getLocation(), sound, volume, pitch);
    }

    /** Whoever leads it decides how it moves. */
    @Override
    protected boolean canRun() {
        return false;
    }
}
