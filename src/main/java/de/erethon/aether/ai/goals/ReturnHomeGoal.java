package de.erethon.aether.ai.goals;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.spawning.EncounterSpawnPlacement;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.event.entity.EntityTargetEvent;

import java.util.EnumSet;

/** Returns an anchored mob after it has chased beyond its home and the surrounding buffer. */
public final class ReturnHomeGoal extends Goal {

    private static final int CHASE_BUFFER = 8;
    private static final int MIN_LEASH_RADIUS = 12;
    private static final int EVENT_IDLE_RADIUS = 12;
    private static final int EVENT_CHASE_BUFFER = 12;
    private static final int EVENT_PATH_TIMEOUT = 160;
    private static final int EVENT_IDLE_TICKS = 60;

    private final AetherBaseMob mob;
    private boolean returning;
    private boolean leashed;
    private int lastTargetTick;
    private int nextPathAttempt;
    private int lastProgressTick;
    private double bestDistance;

    public ReturnHomeGoal(AetherBaseMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!mob.hasHome() || mob.shouldSuppressCombatGoalsFromBehavior()) {
            return false;
        }
        if (mob.hasDefaultEventHome()) {
            if (mob.getTarget() != null) lastTargetTick = mob.tickCount;
            if (!canChaseTo(mob.position())) return true;
            int idleRadius = Math.min(EVENT_IDLE_RADIUS, mob.getHomeRadius());
            return mob.getTarget() == null && mob.tickCount - lastTargetTick >= EVENT_IDLE_TICKS
                    && mob.distanceToSqr(home()) > (double) idleRadius * idleRadius;
        }
        if (isSquadHome()) return mob.getSquad().isReturning(mob);
        int radius = Math.max(MIN_LEASH_RADIUS, mob.getHomeRadius() + CHASE_BUFFER);
        return mob.distanceToSqr(home()) > (double) radius * radius && !mob.isHomeLit();
    }

    @Override
    public boolean canContinueToUse() {
        if (!mob.hasHome() || mob.shouldSuppressCombatGoalsFromBehavior() || mob.isHomeLit()) return false;
        if (mob.hasDefaultEventHome()) {
            if (mob.getTarget() != null) return false;
            int arrivalRadius = Math.clamp(mob.getHomeRadius() / 2, 1, 4);
            return mob.distanceToSqr(home()) > (double) arrivalRadius * arrivalRadius;
        }
        if (isSquadHome()) return mob.getSquad().isReturning(mob);
        return !mob.isWithinHome() && mob.distanceToSqr(home()) > 4;
    }

    @Override
    public void start() {
        returning = true;
        leashed = !mob.hasDefaultEventHome() || !canChaseTo(mob.position());
        mob.setCombatTarget(null, EntityTargetEvent.TargetReason.FORGOT_TARGET);
        mob.setAggressive(false);
        mob.getNavigation().stop();
        nextPathAttempt = mob.tickCount;
        lastProgressTick = mob.tickCount;
        bestDistance = mob.distanceToSqr(home());
    }

    @Override
    public void tick() {
        Vec3 home = home();
        if (mob.hasDefaultEventHome()) {
            double distance = mob.distanceToSqr(home);
            if (distance + 1 < bestDistance) {
                bestDistance = distance;
                lastProgressTick = mob.tickCount;
            } else if (mob.tickCount - lastProgressTick >= EVENT_PATH_TIMEOUT) {
                lastProgressTick = mob.tickCount;
                ServerLevel level = (ServerLevel) mob.level();
                Location safe = EncounterSpawnPlacement.findEventPosition(level, mob,
                        new Location(level.getWorld(), home.x, home.y, home.z));
                if (safe != null && home.distanceToSqr(safe.getX(), safe.getY(), safe.getZ()) < distance) {
                    mob.getNavigation().stop();
                    mob.teleportTo(safe.getX(), safe.getY(), safe.getZ());
                    mob.setDeltaMovement(Vec3.ZERO);
                    mob.resetFallDistance();
                    return;
                }
            }
        }
        if (mob.tickCount < nextPathAttempt || !mob.getNavigation().isDone()) {
            return;
        }

        if (!mob.getNavigation().moveTo(home.x, home.y, home.z, 1.2)) {
            Vec3 waypoint = DefaultRandomPos.getPosTowards(mob, 12, 5, home, Math.PI / 2);
            if (waypoint != null) {
                mob.getNavigation().moveTo(waypoint.x, waypoint.y, waypoint.z, 1.2);
            }
        }
        nextPathAttempt = mob.tickCount + 40;
    }

    @Override
    public void stop() {
        returning = false;
        mob.getNavigation().stop();
    }

    /** An event mob on its way back may pick a new fight again once it is close enough to its home. */
    public boolean blocksTargeting() {
        if (mob.hasDefaultEventHome()) {
            return !canChaseTo(mob.position()) || returning && leashed
                    && mob.distanceToSqr(home()) > (double) mob.getHomeRadius() * mob.getHomeRadius();
        }
        return isSquadHome() ? mob.getSquad().isReturning(mob) : returning || canUse();
    }

    /** The squad then decides when its members go home. */
    private boolean isSquadHome() {
        return mob.getSquad() != null && mob.getSquad().isAnchored();
    }

    /** Event mobs fight anywhere in the area of their event, and a bit beyond their home if that reaches further. */
    public boolean canChaseTo(Vec3 position) {
        int radius = mob.getHomeRadius() + EVENT_CHASE_BUFFER;
        return !mob.hasDefaultEventHome() || !mob.hasHome() || mob.isInEventArea(position)
                || home().distanceToSqr(position) <= (double) radius * radius;
    }

    private Vec3 home() {
        return Vec3.atBottomCenterOf(mob.getHomePosition());
    }
}
