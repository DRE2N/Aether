package de.erethon.aether.ai.tactics;

import de.erethon.aether.Aether;
import de.erethon.aether.creature.AetherBaseMob;
import net.kyori.adventure.text.Component;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Shows the team above each mob what it is up to. */
public final class TacticsDebug {

    private static final int RANGE = 40;
    private static final int UPDATE_TICKS = 4;
    private static final Set<UUID> viewers = new HashSet<>();
    private static final Map<AetherBaseMob, TextDisplay> labels = new HashMap<>();
    private static BukkitTask task;

    private TacticsDebug() {
    }

    /** @return whether the player sees the labels now */
    public static boolean toggle(Player player) {
        boolean added = viewers.add(player.getUniqueId());
        if (!added) viewers.remove(player.getUniqueId());
        if (task == null && added) task = Bukkit.getScheduler().runTaskTimer(Aether.getInstance(), TacticsDebug::update, 1, UPDATE_TICKS);
        return added;
    }

    public static void stop() {
        if (task != null) task.cancel();
        task = null;
        viewers.clear();
        labels.values().forEach(TextDisplay::remove);
        labels.clear();
    }

    public static List<AetherBaseMob> mobsNear(Location location, double range) {
        return location.getNearbyLivingEntities(range).stream().map(entity -> ((CraftEntity) entity).getHandle())
                .filter(AetherBaseMob.class::isInstance).map(AetherBaseMob.class::cast).filter(LivingEntity::isAlive).toList();
    }

    private static void update() {
        viewers.removeIf(id -> Bukkit.getPlayer(id) == null);
        if (viewers.isEmpty()) {
            stop();
            return;
        }
        Set<AetherBaseMob> shown = new HashSet<>();
        for (UUID id : viewers) {
            Player viewer = Bukkit.getPlayer(id);
            for (AetherBaseMob mob : mobsNear(viewer.getLocation(), RANGE)) {
                Location place = new Location(mob.level().getWorld(), mob.getX(), mob.getY() + mob.getBbHeight() + 0.7, mob.getZ());
                TextDisplay label = labels.get(mob);
                if (label == null || !label.isValid()) {
                    label = place.getWorld().spawn(place, TextDisplay.class, display -> {
                        display.setPersistent(false);
                        display.setVisibleByDefault(false);
                        display.setBillboard(Display.Billboard.CENTER);
                        display.setTeleportDuration(UPDATE_TICKS);
                    });
                    labels.put(mob, label);
                }
                viewer.showEntity(Aether.getInstance(), label);
                if (shown.add(mob)) {
                    label.teleport(place);
                    label.text(Component.text(String.join("\n", describe(mob))));
                }
            }
        }
        labels.entrySet().removeIf(entry -> {
            if (shown.contains(entry.getKey())) return false;
            entry.getValue().remove();
            return true;
        });
    }

    public static List<String> describe(AetherBaseMob mob) {
        Squad squad = mob.getSquad();
        LivingEntity target = mob.getTarget();
        String state = squad != null && squad.isReturning(mob) ? "returning home"
                : target == null ? "calm"
                : mob.getTactics().isOutOfReach() ? "out of reach, " + mob.describeOutOfReach()
                : mob.getTactics().firingSpot() != null ? "looking for a shot"
                : mob.getTactics().order() != null ? mob.getTactics().order().duty().name().toLowerCase(Locale.ROOT).replace('_', ' ')
                : mob.getTactics().isBlocked() ? "fighting, no way" : "fighting";
        if (mob.getTactics().action() != null) state = mob.getTactics().action();
        if (mob.getTactics().isFurious()) state += ", furious";
        String who = target == null ? "no target" : String.format(Locale.ROOT, "%s, %.0f away", target.getName().getString(), mob.distanceTo(target));
        String home = squad == null || !squad.isAnchored() || !mob.hasHome() ? "no squad home" : String.format(Locale.ROOT, "home %.0f/%d/%d, contact %.0f s ago, squad of %d",
                Squad.distanceToHome(mob, mob.position()), Squad.chaseRange(mob), Squad.maxChaseRange(mob), squad.ticksSinceContact() / 20.0, squad.members().size());
        String group = squad == null ? "alone" : squad.tactician().style().id() + (squad.tactician().leader() == mob ? " leader" : "")
                + (squad.tactician().technique() == null ? "" : ", " + squad.tactician().technique().id()) + ", " + squad.tactician().describePlan();
        return List.of(state, who, group, home);
    }
}
