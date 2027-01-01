package de.erethon.aether.combat;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.hecate.Hecate;
import de.erethon.hecate.ui.EntityStatusDisplay;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import de.erethon.spellbook.spells.vfx.SkillLook;
import de.erethon.spellbook.spells.vfx.SkillModel;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.GameMode;

import java.util.stream.Stream;

/**
 * Defiance window owned by one configured Aether mob, shown below the health on its nameplate. All values are encounter
 * settings.
 */
public final class BossBreakbar {

    private final AetherBaseMob mob;
    private final double maximum;
    private double windowMaximum;
    private final boolean autoWindow;
    private final int windowTicks;
    private final int intervalTicks;
    private final int brokenTicks;
    private final double exposedMultiplier;
    private final double viewRadius;
    private int untilWindow = 40;
    private int windowRemaining;
    private int brokenRemaining;
    private int ticks;
    private double pressure;
    private boolean wasNoAi;
    private boolean audiencePresent;
    private boolean failed;

    public BossBreakbar(AetherBaseMob mob, double maximum, int windowTicks, int intervalTicks,
                        int brokenTicks, double exposedMultiplier, double viewRadius,
                        boolean autoWindow) {
        this.mob = mob;
        this.maximum = Math.max(1.0, maximum);
        this.windowMaximum = this.maximum;
        this.autoWindow = autoWindow;
        this.windowTicks = Math.max(20, windowTicks);
        this.intervalTicks = Math.max(this.windowTicks + 20, intervalTicks);
        this.brokenTicks = Math.max(20, brokenTicks);
        this.exposedMultiplier = Math.max(1.0, exposedMultiplier);
        this.viewRadius = Math.max(8.0, viewRadius);
    }

    public void tick() {
        if (mob.isDeadOrDying() || !mob.isAlive()) {
            close();
            return;
        }
        if (++ticks % 10 == 0) audiencePresent = hasAudience();
        if (!audiencePresent) {
            if (brokenRemaining > 0) mob.setNoAi(wasNoAi);
            brokenRemaining = 0;
            windowRemaining = 0;
            pressure = 0;
            failed = false;
            untilWindow = 40;
            show();
            return;
        }
        if (brokenRemaining > 0) {
            if (--brokenRemaining == 0) {
                mob.setNoAi(wasNoAi);
                pressure = 0;
                untilWindow = Math.max(20, intervalTicks - windowTicks);
            }
        } else if (windowRemaining > 0) {
            if (--windowRemaining == 0) {
                pressure = 0;
                failed = true;
                untilWindow = Math.max(20, intervalTicks - windowTicks);
            }
        } else if (autoWindow && --untilWindow <= 0) {
            openWindow();
        }
        show();
    }

    private void show() {
        Hecate hecate = Hecate.getInstance();
        EntityStatusDisplay nameplate = hecate == null || hecate.getStatusDisplayManager() == null ? null
                : hecate.getStatusDisplayManager().getStatusDisplay(mob.getBukkitLivingEntity());
        if (nameplate == null) return;
        if (brokenRemaining > 0) nameplate.showBreakbar((double) brokenRemaining / brokenTicks, true);
        else if (windowRemaining > 0) nameplate.showBreakbar(1 - pressure / windowMaximum, false);
        else nameplate.hideBreakbar();
    }

    public void openWindow() {
        if (brokenRemaining > 0 || windowRemaining > 0) return;
        audiencePresent = hasAudience();
        long nearbyParticipants = audience()
                .filter(player -> player.getGameMode() != GameMode.SPECTATOR
                        && player.getLocation().distanceSquared(mob.getBukkitLivingEntity().getLocation()) <= 144)
                .count();
        windowMaximum = maximum * (1.0 + 0.4 * Math.max(0, Math.min(4, nearbyParticipants) - 1));
        pressure = 0;
        failed = false;
        windowRemaining = windowTicks;
        mob.getBukkitLivingEntity().getWorld().playSound(mob.getBukkitLivingEntity().getLocation(),
                Sound.BLOCK_BEACON_ACTIVATE, 1.0f, 0.85f);
        show();
    }

    public boolean apply(double amount) {
        if (windowRemaining <= 0 || brokenRemaining > 0 || !Double.isFinite(amount)) return false;
        pressure = Math.min(windowMaximum, pressure + Math.max(0, amount));
        if (pressure >= windowMaximum) {
            windowRemaining = 0;
            brokenRemaining = brokenTicks;
            wasNoAi = mob.isNoAi();
            mob.setNoAi(true);
            var location = mob.getBukkitLivingEntity().getLocation();
            location.getWorld().playSound(location, Sound.BLOCK_ANVIL_BREAK, 1.2f, 0.9f);
            location.add(0, mob.getBukkitLivingEntity().getHeight() * 0.5, 0);
            PlainParticles.show(mob.getBukkitLivingEntity(), location, viewer -> viewer.spawnParticle(Particle.ENCHANTED_HIT, location, 24, 0.7, 0.7, 0.7, 0.1));
            SkillModel.scatter(SkillLook.painted(mob.getBukkitLivingEntity()), location, null, "swordstorm", "shard", 8, 2, 1, 0.8f, 10);
        }
        show();
        return true;
    }

    public boolean isActive() { return windowRemaining > 0; }
    public boolean isBroken() { return brokenRemaining > 0; }
    /** Stays true after a missed window until the next authored window opens. */
    public boolean hasFailed() { return failed; }
    public double damageMultiplier() { return isBroken() ? exposedMultiplier : 1.0; }

    /** Players near enough to take part. Without any, the mob does not open windows. */
    private Stream<Player> audience() {
        var entity = mob.getBukkitLivingEntity();
        return entity.getWorld().getNearbyPlayers(entity.getLocation(), viewRadius).stream()
                .filter(player -> QxlInstanceScope.canInteract(mob, player) && player.canSee(entity));
    }

    private boolean hasAudience() {
        return audience().findAny().isPresent();
    }

    public void close() {
        if (brokenRemaining > 0 && !mob.isRemoved()) mob.setNoAi(wasNoAi);
        brokenRemaining = 0;
        windowRemaining = 0;
        show();
    }
}
