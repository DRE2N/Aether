package de.erethon.aether.listener;

import de.erethon.aether.combat.Weakness;
import org.bukkit.entity.Projectile;
import com.destroystokyo.paper.event.entity.EntityKnockbackByEntityEvent;
import com.destroystokyo.paper.event.entity.ProjectileCollideEvent;
import de.erethon.aether.Aether;
import de.erethon.aether.combat.BossBreakbar;
import de.erethon.aether.combat.BreakbarSettings;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.boss.ActionBoss;
import de.erethon.aether.creature.boss.ZamuelBoss;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.papyrus.entities.CraftCustomMob;
import de.erethon.papyrus.combat.BossControlEvent;
import de.erethon.spellbook.api.SpellEffectAddEvent;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.Set;

public class EntityListener implements Listener {

    private static final Set<String> BOSS_CONTROL_EFFECTS = Set.of(
            "StunEffect", "FearEffect", "SilenceEffect", "SlowEffect", "BlindnessEffect");
    private static final Set<String> HARD_CONTROL_EFFECTS = Set.of("StunEffect", "FearEffect");
    /** Skills that send their own pressure also apply the effect; skip the effect for this many ticks. */
    private static final int AUTHORED_PRESSURE_GRACE_TICKS = 5;

    private record AuthoredPressure(UUID actor, int tick) {}
    private final Map<UUID, AuthoredPressure> lastAuthoredPressure = new HashMap<>();

    Aether plugin = Aether.getInstance();

    public EntityListener(Aether plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onWeaknessHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof CraftCustomMob mob) || !(mob.getHandle() instanceof AetherBaseMob aetherMob)
                || aetherMob.getData() == null || !(attacker(event.getDamager()) instanceof LivingEntity attacker)) return;
        Weakness weakness = aetherMob.getData().getWeakness();
        if (weakness != null) event.setDamage(event.getDamage() * weakness.factor(attacker));
    }

    private static Entity attacker(Entity damager) {
        return damager instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter ? shooter : damager;
    }

    @EventHandler
    public void onBossControl(BossControlEvent event) {
        if (event.getTarget() instanceof CraftCustomMob mob && mob.getHandle() instanceof ActionBoss boss) {
            boolean accepted = QxlInstanceScope.canInteract(boss, event.getActor()) && boss.canBeControlledBy(event.getActor()) && boss.onControl(event.getPressure());
            event.setResult(accepted, boss.isBreakbarBroken());
            return;
        }
        if (!(event.getTarget() instanceof CraftCustomMob mob)
                || !(mob.getHandle() instanceof AetherBaseMob aetherMob)
                || aetherMob.getBossBreakbar() == null) return;
        if (!QxlInstanceScope.canInteract(aetherMob, event.getActor())
                || aetherMob.getData().isInvulnerable()
                || (event.getActor() instanceof Player && aetherMob.getData().isInvulnerableToPlayers())) {
            event.setResult(false, aetherMob.getBossBreakbar().isBroken());
            return;
        }
        boolean accepted = aetherMob.getBossBreakbar().apply(event.getPressure());
        lastAuthoredPressure.values().removeIf(old -> Bukkit.getCurrentTick() - old.tick() > 100); // Only needed for a few ticks
        lastAuthoredPressure.put(mob.getUniqueId(), new AuthoredPressure(event.getActor().getUniqueId(), Bukkit.getCurrentTick()));
        event.setResult(accepted, aetherMob.getBossBreakbar().isBroken());
    }

    /** Crowd control a breakbar boss ignores still wears its bar down, scaled by the control's duration. */
    private void controlToPressure(CraftCustomMob mob, AetherBaseMob aetherMob, SpellEffectAddEvent event) {
        BossBreakbar bar = aetherMob.getBossBreakbar();
        if (event.wasExtended() || !bar.isActive() || !(event.getEffect().getCaster() instanceof LivingEntity caster)) return;
        if (!QxlInstanceScope.canInteract(aetherMob, caster) || aetherMob.getData().isInvulnerable()
                || (caster instanceof Player && aetherMob.getData().isInvulnerableToPlayers())) return;
        double seconds = Math.max(0, event.getEffect().getTicksLeft()) / 20.0;
        double weight = HARD_CONTROL_EFFECTS.contains(event.getEffect().getClass().getSimpleName()) ? 1.0 : BreakbarSettings.SOFT_CC_WEIGHT;
        double pressure = seconds * weight * aetherMob.getData().getBossBreakbarCcPressurePerSecond();
        if (pressure <= 0) return;
        int appliedAt = Bukkit.getCurrentTick();
        // Skills may send their own pressure before or after applying the effect; wait a tick so both orders dedupe.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!mob.isValid() || aetherMob.getBossBreakbar() != bar) return;
            AuthoredPressure authored = lastAuthoredPressure.get(mob.getUniqueId());
            if (authored != null && authored.actor().equals(caster.getUniqueId())
                    && Math.abs(authored.tick() - appliedAt) <= AUTHORED_PRESSURE_GRACE_TICKS) return;
            bar.apply(pressure);
        }, 1L);
    }

    @EventHandler
    public void onEntityDeath(SpellEffectAddEvent event) {
        LivingEntity entity = (LivingEntity) event.getTarget();
        // What a dome throws back leaves no effects on him.
        if (entity instanceof CraftCustomMob mob && mob.getHandle() instanceof ZamuelBoss zamuel && zamuel.isReflecting()) {
            event.setCancelled(true);
            return;
        }
        if (entity instanceof CraftCustomMob mob && mob.getHandle() instanceof AetherBaseMob aetherMob) {
            if (aetherMob.getBossBreakbar() != null
                    && BOSS_CONTROL_EFFECTS.contains(event.getEffect().getClass().getSimpleName())) {
                event.setCancelled(true);
                controlToPressure(mob, aetherMob, event);
                return;
            }
            if (event.getEffect().getCaster() instanceof Entity caster
                    && !QxlInstanceScope.canInteract(aetherMob, caster)) {
                event.setCancelled(true);
                return;
            }
            if (aetherMob.getData().isInvulnerable()) {
                event.setCancelled(true);
                return;
            }
            if (aetherMob.getData().isInvulnerableToPlayers() && event.getEffect().getCaster() instanceof Player) {
                event.setCancelled(true);;
            }
        }
        if (entity instanceof Player && event.getEffect().getCaster() instanceof Entity caster) {
            AetherBaseMob aetherMob = QxlInstanceScope.getAetherMob(caster);
            if (aetherMob != null && !QxlInstanceScope.canInteract(aetherMob, entity)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onEntityDamage(EntityKnockbackEvent event) {
        if (event.getEntity() instanceof CraftCustomMob mob && mob.getHandle() instanceof AetherBaseMob aetherMob) {
            if (aetherMob.getBossBreakbar() != null) {
                event.setCancelled(true);
                return;
            }
            if (aetherMob.getData().isInvulnerable()) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onEntityDamage(EntityKnockbackByEntityEvent event) {
        if (event.getEntity() instanceof CraftCustomMob mob && mob.getHandle() instanceof AetherBaseMob aetherMob) {
            if (aetherMob.getBossBreakbar() != null) {
                event.setCancelled(true);
                return;
            }
            if (!QxlInstanceScope.canInteract(aetherMob, event.getHitBy())) {
                event.setCancelled(true);
                return;
            }
            if (aetherMob.getData().isInvulnerableToPlayers() && event.getHitBy() instanceof Player) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        Entity source = QxlInstanceScope.resolveSource(event.getDamager());
        AetherBaseMob damagedMob = QxlInstanceScope.getAetherMob(event.getEntity());
        if (damagedMob != null && source != null && !QxlInstanceScope.canInteract(damagedMob, source)) {
            event.setCancelled(true);
            return;
        }
        AetherBaseMob attackingMob = source == null ? null : QxlInstanceScope.getAetherMob(source);
        if (attackingMob != null && !QxlInstanceScope.canInteract(attackingMob, event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onProjectileCollide(ProjectileCollideEvent event) {
        if (!(event.getEntity().getShooter() instanceof Entity shooter)) {
            return;
        }
        AetherBaseMob shootingMob = QxlInstanceScope.getAetherMob(shooter);
        if (shootingMob != null && !QxlInstanceScope.canInteract(shootingMob, event.getCollidedWith())) {
            event.setCancelled(true);
            return;
        }
        AetherBaseMob collidedMob = QxlInstanceScope.getAetherMob(event.getCollidedWith());
        if (collidedMob != null && !QxlInstanceScope.canInteract(collidedMob, shooter)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onTrackingStart(PlayerTrackEntityEvent event) {
        if (event.getEntity() instanceof CraftCustomMob mob && mob.getHandle() instanceof AetherBaseMob aetherMob) {
            if (!Objects.equals(aetherMob.getInstanceScope(),
                    QxlInstanceScope.getPlayerScope(event.getPlayer()))) {
                event.setCancelled(true);
                return;
            }
            if (aetherMob.holder != null) {
                event.setCancelled(!aetherMob.holder.checkVisibilityConditions(event.getPlayer()));
            }
        }
    }

}
