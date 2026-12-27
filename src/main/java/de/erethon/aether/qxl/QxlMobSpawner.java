package de.erethon.aether.qxl;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.spawning.EncounterSpawnPlacement;
import de.erethon.questsxl.livingworld.QEvent;
import de.erethon.questsxl.runtime.RuntimeScope;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.server.level.ServerLevel;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.List;
import java.util.function.BiConsumer;

public final class QxlMobSpawner {
    private static final int DEFAULT_EVENT_HOME_RANGE = 32;
    private static final int PLACEMENT_RETRIES = 10;
    private static final long PLACEMENT_RETRY_DELAY = 10L;

    private QxlMobSpawner() {}

    public static AetherBaseMob create(NPCData data, Location location, int level) throws ReflectiveOperationException {
        Class<? extends AetherBaseMob> type = data.getEntityClass();
        AetherBaseMob mob = level < 0
                ? type.getConstructor(NPCData.class, World.class).newInstance(data, location.getWorld())
                : type.getConstructor(NPCData.class, World.class, Integer.class).newInstance(data, location.getWorld(), level);
        mob.setPos(location.getX(), location.getY(), location.getZ());
        return mob;
    }

    public static AetherBaseMob spawnDefenseMob(NPCData data, Location location, int level, QEvent event)
            throws ReflectiveOperationException {
        AetherBaseMob mob = create(data, location, level);
        try {
            Location center = event.getLocation();
            double rangeSquared = (double) event.getRange() * event.getRange();
            if (!EncounterSpawnPlacement.placeAtAuthoredPoint((ServerLevel) mob.level(), mob, location,
                    point -> point.getWorld().equals(center.getWorld()) && point.distanceSquared(center) <= rangeSquared)) {
                throw new PlacementUnavailable("No safe, ticking spawn position within three blocks of the approved point.");
            }
            addEventMob(mob, event);
            return mob;
        } catch (RuntimeException exception) {
            mob.remove(RemovalReason.DISCARDED);
            throw exception;
        }
    }

    public static void addEventMob(AetherBaseMob mob, QEvent event) {
        if (mob.isRemoved()) throw new IllegalStateException("The mob rejected its spawn.");
        if (!mob.attachToEvent(event)) throw new IllegalStateException("Event is no longer active.");
        try {
            mob.addToWorld();
            if (!mob.getBukkitEntity().isValid()) throw new IllegalStateException("The server rejected the spawn.");
        } catch (RuntimeException exception) {
            event.forgetMob(mob.getUUID());
            mob.remove(RemovalReason.DISCARDED);
            throw exception;
        }
    }

    public static void setDefaultEventHome(AetherBaseMob mob, QEvent event) {
        mob.setDefaultEventHome(Math.min(DEFAULT_EVENT_HOME_RANGE, Math.max(1, event.getRange())),
                event.getLocation(), event.getRange());
    }

    public static <T> void spawnBatch(RuntimeScope scope, List<T> requests, SpawnAttempt<T> spawn,
                                      Runnable complete, BiConsumer<T, Exception> failed) {
        spawnBatch(scope, requests, spawn, complete, failed, false);
    }

    /** @param optional whether to go on without those that find no room */
    public static <T> void spawnBatch(RuntimeScope scope, List<T> requests, SpawnAttempt<T> spawn,
                                      Runnable complete, BiConsumer<T, Exception> failed, boolean optional) {
        spawnRemaining(scope, requests, spawn, complete, failed, optional, 0, 0);
    }

    private static <T> void spawnRemaining(RuntimeScope scope, List<T> requests, SpawnAttempt<T> spawn,
                                            Runnable complete, BiConsumer<T, Exception> failed, boolean optional,
                                            int start, int retries) {
        for (int index = start; index < requests.size() && !scope.isClosed(); index++) {
            T request = requests.get(index);
            try {
                spawn.attempt(request);
            } catch (PlacementUnavailable unavailable) {
                if (scope.isClosed()) return;
                if (retries == PLACEMENT_RETRIES && optional) {
                    retries = 0;
                    continue;
                }
                if (retries == PLACEMENT_RETRIES) {
                    failed.accept(request, unavailable);
                } else {
                    int pending = index;
                    int nextRetry = retries + 1;
                    scope.later(() -> spawnRemaining(scope, requests, spawn, complete, failed, optional, pending, nextRetry),
                            PLACEMENT_RETRY_DELAY);
                }
                return;
            } catch (ReflectiveOperationException | RuntimeException exception) {
                if (!scope.isClosed()) failed.accept(request, exception);
                return;
            }
            retries = 0;
        }
        if (!scope.isClosed()) complete.run();
    }

    @FunctionalInterface
    public interface SpawnAttempt<T> {
        void attempt(T request) throws ReflectiveOperationException;
    }

    public static final class PlacementUnavailable extends RuntimeException {
        public PlacementUnavailable(String reason) {
            super(reason);
        }
    }
}
