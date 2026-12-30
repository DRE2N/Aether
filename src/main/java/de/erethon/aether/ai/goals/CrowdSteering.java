package de.erethon.aether.ai.goals;

import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.*;

import static de.erethon.aether.ai.goals.CombatPerception.*;

final class CrowdSteering {
    private record Bucket(UUID world, String scope, int x, int y, int z) {
    }

    private record Direction(Actor source, Bucket bucket, Vec3 unit) {
    }

    private record Frame(int tick, int generation, Map<Integer, Direction> directions) {
    }

    private volatile Frame frame;
    private volatile boolean busy;
    volatile long completed;
    volatile long vectors;

    boolean ready() {
        return !busy;
    }

    void submit(Map<Cell, List<Group>> snapshot, int tick, int generation, Executor workers) {
        busy = true;
        try {
            workers.execute(() -> {
                try {
                    var grid = new HashMap<Bucket, List<Actor>>();
                    snapshot.forEach((cell, teams) -> {
                        for (var team : teams)
                            for (var actor : team.members()) {
                                if (!AetherBaseMob.class.isAssignableFrom(actor.type())) continue;
                                Bucket key = new Bucket(cell.world(), cell.scope(), (int) Math.floor(actor.x() / 4),
                                        (int) Math.floor(actor.y() / 4), (int) Math.floor(actor.z() / 4));
                                grid.computeIfAbsent(key, k -> new ArrayList<>()).add(actor);
                            }
                    });
                    var cells = List.copyOf(grid.entrySet());
                    int partitions = Math.min(3, Math.max(1, cells.size()));
                    List<CompletableFuture<Map<Integer, Direction>>> parts = new ArrayList<>();
                    for (int i = 0; i < partitions; i++) {
                        int from = i * cells.size() / partitions, to = (i + 1) * cells.size() / partitions;
                        parts.add(CompletableFuture.supplyAsync(() -> solveCells(cells.subList(from, to), grid, tick), workers));
                    }
                    CompletableFuture.allOf(parts.toArray(CompletableFuture[]::new)).whenComplete((ignored, error) -> {
                        try {
                            if (error == null) {
                                var directions = new HashMap<Integer, Direction>();
                                for (var part : parts) directions.putAll(part.getNow(Map.of()));
                                frame = new Frame(tick, generation, directions);
                                vectors += directions.size();
                                completed++;
                            }
                        } finally {
                            busy = false;
                        }
                    });
                } catch (RejectedExecutionException overloaded) {
                    busy = false;
                } catch (Throwable failure) {
                    busy = false; // Also after an Error, or no mob would be steered again
                    throw failure;
                }
            });
        } catch (RejectedExecutionException overloaded) {
            busy = false;
        }
    }

    private static Map<Integer, Direction> solveCells(List<Map.Entry<Bucket, List<Actor>>> cells,
                                                      Map<Bucket, List<Actor>> grid, int tick) {
        var directions = new HashMap<Integer, Direction>();
        for (var entry : cells) {
            if (Thread.currentThread().isInterrupted()) break;
            Bucket key = entry.getKey();
            var adjacent = new ArrayList<List<Actor>>();
            for (int y = -1; y <= 1; y++)
                for (int z = -1; z <= 1; z++)
                    for (int x = -1; x <= 1; x++) {
                        var group = grid.get(new Bucket(key.world, key.scope, key.x + x, key.y + y, key.z + z));
                        if (group != null) adjacent.add(group);
                    }
            for (Actor a : entry.getValue()) {
                Vec3 unit = direction(a, adjacent, tick);
                if (unit != Vec3.ZERO) directions.put(a.id(), new Direction(a, key, unit));
            }
        }
        return directions;
    }

    private static Vec3 direction(Actor a, List<List<Actor>> adjacent, int tick) {
        double x = 0, z = 0;
        int count = 0;
        for (var group : adjacent) {
            int n = group.size(), samples = Math.min(n, 12);
            int index = Math.floorMod(a.id() + tick, n);
            for (int i = 0; i < samples; i++) {
                Actor b = group.get((index + (int) ((long) i * n / samples)) % n);
                double dx = a.x() - b.x(), dz = a.z() - b.z();
                double reach = 1.8 + (a.width() + b.width()) / 2;
                if (a == b || Math.abs(dx) >= reach || Math.abs(dz) >= reach
                        || a.y() > b.y() + b.height() + 1.8 || b.y() > a.y() + a.height() + 1.8) continue;
                x += dx;
                z += dz;
                count++;
            }
        }
        if (count < 2) return Vec3.ZERO;
        double length = Math.hypot(x, z);
        if (length > 0.01) return new Vec3(x / length, 0, z / length);
        double angle = a.id() * 2.399963229728653;
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    Vec3 offset(AetherBaseMob mob, double distance, int generation) {
        Frame view = frame;
        if (view == null || generation != view.generation || MinecraftServer.currentTick - view.tick > 14) return Vec3.ZERO;
        var dir = view.directions.get(mob.getId());
        if (dir == null || (mob.getTarget() == null ? -1 : mob.getTarget().getId()) != dir.source.target()
                || !Objects.equals(dir.bucket.scope, mob.getInstanceScope()) || !dir.bucket.world.equals(mob.level().getWorld().getUID())
                || mob.distanceToSqr(dir.source.x(), dir.source.y(), dir.source.z()) > 4) return Vec3.ZERO;
        return dir.unit.scale(distance);
    }
}
