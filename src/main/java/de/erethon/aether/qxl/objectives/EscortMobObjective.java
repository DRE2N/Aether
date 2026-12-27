package de.erethon.aether.qxl.objectives;

import de.erethon.aether.Aether;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.events.CreatureDeathEvent;
import de.erethon.aether.qxl.QxlMobSpawner;
import de.erethon.aether.spawning.EncounterSpawnPlacement;
import de.erethon.questsxl.common.doc.QLoadableDoc;
import de.erethon.questsxl.common.doc.QParamDoc;
import de.erethon.questsxl.common.script.QConfig;
import de.erethon.questsxl.common.script.QLocation;
import de.erethon.questsxl.common.script.QTranslatable;
import de.erethon.questsxl.component.objective.ActiveObjective;
import de.erethon.questsxl.component.objective.QBaseObjective;
import de.erethon.questsxl.livingworld.QEvent;
import de.erethon.questsxl.player.QPlayer;
import de.erethon.questsxl.runtime.RuntimeStateSpec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@QLoadableDoc(value = "escort_mob", contexts = "events",
        description = "A mob walks to a place, but only while someone is with it. Completed when it arrives. The event fails if it dies.",
        shortExample = "<YAML section required>",
        longExample = {"escort:", "  type: escort_mob", "  mob: Villager", "  location:", "    x: 1", "    y: 64", "    z: 3",
                "  destination:", "    x: 60", "    y: 64", "    z: 3"})
public final class EscortMobObjective extends QBaseObjective<CreatureDeathEvent> {

    private static final RuntimeStateSpec<Escort> STATE = RuntimeStateSpec.activation("escort-mob", ignored -> new Escort());
    private static final int CHECK_TICKS = 10;
    private static final int STUCK_CHECKS = 16;
    private static final int STUCK_STEP = 5;
    private static final double ARRIVAL = 3;

    @QParamDoc(name = "mob", description = "The ID of the mob to escort", required = true)
    private NPCData mob;
    @QParamDoc(name = "location", description = "Where the mob appears. QLocation", required = true)
    private QLocation location;
    @QParamDoc(name = "destination", description = "Where the mob wants to go. QLocation", required = true)
    private QLocation destination;
    @QParamDoc(name = "level", description = "Override the mob's level. Default: -1 (no override)", def = "-1")
    private int level;
    @QParamDoc(name = "range", description = "How close someone has to be for the mob to walk on", def = "12")
    private int range;
    @QParamDoc(name = "speed", description = "How fast it walks. 1 is its normal speed", def = "1")
    private double speed;

    private static final class Escort {
        private AetherBaseMob mob;
        private Location goal;
        private boolean walking;
        private double best = Double.MAX_VALUE;
        private int stuck;
    }

    @Override
    public Optional<RuntimeStateSpec<Escort>> runtimeStateSpec() {
        return Optional.of(STATE);
    }

    @Override
    public void onStart(ActiveObjective active) {
        if (!(active.getHolder() instanceof QEvent event)) throw new IllegalArgumentException("escort_mob belongs to an event.");
        Escort escort = active.state(STATE);
        escort.goal = destination.get(event.getLocation());
        Location start = location.get(event.getLocation());
        QxlMobSpawner.spawnBatch(active.getRuntimeScope(), List.of(start), point -> {
            escort.mob = QxlMobSpawner.spawnDefenseMob(mob, point, level, event);
            escort.mob.clearHome();
            escort.mob.getGoalSelector().addGoal(-3, new Walk(escort, speed));
        }, () -> active.getRuntimeScope().repeating(() -> tick(active, event, escort), CHECK_TICKS, CHECK_TICKS), (point, exception) -> {
            event.getTrace().add("failure", "Could not spawn " + mob.getID() + " (" + exception.getMessage() + ")");
            event.stop(true);
        });
    }

    private void tick(ActiveObjective active, QEvent event, Escort escort) {
        if (!active.isRunning() || !event.isCurrentStage(active.getStage())) return;
        AetherBaseMob mob = escort.mob;
        if (mob.isRemoved()) {
            // Its death already ended the event. This is for everything else that could take it away.
            event.getTrace().add("failure", this.mob.getID() + " is gone");
            event.stop(true);
            return;
        }
        Location at = mob.getBukkitEntity().getLocation();
        Set<QPlayer> companions = event.getPlayersInRange().stream().filter(event::acceptsSignalFrom)
                .filter(player -> isWith(player.getPlayer(), at)).collect(Collectors.toSet());
        escort.walking = !companions.isEmpty();
        if (!escort.walking) {
            mob.getNavigation().stop();
            return;
        }
        double distance = Math.hypot(at.getX() - escort.goal.getX(), at.getZ() - escort.goal.getZ());
        if (distance <= ARRIVAL) {
            event.withObjectiveContributors(companions, () -> checkCompletion(active, this, event));
            return;
        }
        if (distance < escort.best - 0.5) {
            escort.best = distance;
            escort.stuck = 0;
        } else if (++escort.stuck >= STUCK_CHECKS) {
            escort.stuck = 0;
            skipAhead(mob, at, escort.goal, distance);
        }
    }

    private boolean isWith(Player player, Location at) {
        return !player.isDead() && player.getGameMode() != GameMode.SPECTATOR && player.getWorld().equals(at.getWorld())
                && player.getLocation().distanceSquared(at) <= (double) range * range;
    }

    /** Walls and holes in the way should not end an escort. */
    private static void skipAhead(AetherBaseMob mob, Location at, Location goal, double distance) {
        double step = Math.min(1, STUCK_STEP / distance);
        Location ahead = at.clone().add((goal.getX() - at.getX()) * step, 0, (goal.getZ() - at.getZ()) * step);
        ahead.setY(ahead.getWorld().getHighestBlockYAt(ahead, org.bukkit.HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1);
        Location safe = EncounterSpawnPlacement.findEventPosition((ServerLevel) mob.level(), mob, ahead);
        if (safe == null) return;
        mob.getNavigation().stop();
        mob.teleportTo(safe.getX(), safe.getY(), safe.getZ());
        mob.setDeltaMovement(Vec3.ZERO);
        mob.resetFallDistance();
    }

    @Override
    public void check(ActiveObjective active, CreatureDeathEvent death) {
        if (!(active.getHolder() instanceof QEvent event) || active.state(STATE).mob != death.getMob()) return;
        event.getTrace().add("failure", mob.getID() + " died");
        event.stop(true);
    }

    @Override
    public QLocation guideLocation() {
        return destination;
    }

    @Override
    public void load(QConfig cfg) {
        super.load(cfg);
        String id = cfg.getString("mob");
        mob = id == null ? null : Aether.getInstance().getCreatureManager().getByID(id);
        if (mob == null) throw new IllegalArgumentException("Unknown mob " + id + ".");
        location = cfg.getQLocation("location");
        destination = cfg.getQLocation("destination");
        if (location == null || destination == null) throw new IllegalArgumentException("escort_mob needs a location and a destination.");
        level = cfg.getInt("level", -1);
        range = cfg.getInt("range", 12);
        speed = cfg.getDouble("speed", 1);
        if (range < 3 || range > 64) throw new IllegalArgumentException("range must be between 3 and 64.");
        if (speed < 0.3 || speed > 3) throw new IllegalArgumentException("speed must be between 0.3 and 3.");
    }

    @Override
    protected QTranslatable getDefaultDisplayText(Player player) {
        return QTranslatable.fromString("en=Stay close and protect them; de=Bleib in der Nähe und beschütze sie");
    }

    @Override
    public Class<CreatureDeathEvent> getEventType() {
        return CreatureDeathEvent.class;
    }

    /** Takes over the movement, because everything else the mob does is for standing around. */
    private static final class Walk extends Goal {
        private final Escort escort;
        private final double speed;
        private int nextPath;

        private Walk(Escort escort, double speed) {
            this.escort = escort;
            this.speed = speed;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return escort.goal != null;
        }

        @Override
        public void tick() {
            AetherBaseMob mob = escort.mob;
            if (!escort.walking || mob.tickCount < nextPath || !mob.getNavigation().isDone()) return;
            nextPath = mob.tickCount + 10;
            Vec3 goal = new Vec3(escort.goal.getX(), escort.goal.getY(), escort.goal.getZ());
            if (mob.distanceToSqr(goal) < 14 * 14 && mob.getNavigation().moveTo(goal.x, goal.y, goal.z, speed)) return;
            Vec3 waypoint = DefaultRandomPos.getPosTowards(mob, 12, 5, goal, Math.PI / 6);
            if (waypoint != null) mob.getNavigation().moveTo(waypoint.x, waypoint.y, waypoint.z, speed);
            else mob.getNavigation().moveTo(goal.x, goal.y, goal.z, speed);
        }
    }
}
