package de.erethon.aether.ai.goals;

import de.erethon.aether.Aether;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.spellbook.Spellbook;
import de.erethon.spellbook.teams.SpellbookTeam;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.entity.CraftPlayer;

import java.util.*;
import java.util.concurrent.*;

/** Only immutable combatant values and request mailboxes cross the tick-thread boundary. */
public final class CombatPerception {
    record Cell(UUID world, String scope, int x, int y, int z) {
        static Cell at(LivingEntity e, String scope) {
            return new Cell(e.level().getWorld().getUID(), scope, e.getBlockX() >> 4, e.getBlockY() >> 4, e.getBlockZ() >> 4);
        }
    }

    record Actor(int id, Class<?> type, int team, double x, double y, double z, float width, float height, int target) {}
    record Group(int team, List<Actor> members) {}
    private record Entry(Cell cell, Actor actor) {}
    private record Query(Entry origin, Class<?> type, double range, boolean debug, Set<Integer> rejected,
                         CompletableFuture<int[]> answer) {}

    private static final int BATCH = 64;
    private static CombatPerception instance;
    private final Map<Integer, Entry> entries = new HashMap<>();
    private final Map<Cell, Map<Integer, Actor>> cells = new HashMap<>();
    private final Map<Cell, List<Group>> published = new HashMap<>();
    private final Set<Cell> dirty = new HashSet<>();
    private final Map<SpellbookTeam, Integer> teams = new IdentityHashMap<>();
    private final Map<Cell, List<Query>> requests = new LinkedHashMap<>();
    private final Map<Cell, List<Query>> combatRequests = new LinkedHashMap<>();
    private final Set<Integer> players = new HashSet<>();
    private final Map<Cell, Map<Integer, Integer>> arrivals = new HashMap<>();
    private int generation;
    private Map<Cell, List<Group>> snapshot = Map.of();
    private final ThreadPoolExecutor workers;
    private final CrowdSteering steering = new CrowdSteering();
    private int requestCount;
    private long submitted, dropped, accepted, stale;
    private final java.util.concurrent.atomic.LongAdder searched = new java.util.concurrent.atomic.LongAdder();
    private final java.util.concurrent.atomic.LongAdder examined = new java.util.concurrent.atomic.LongAdder();
    private final java.util.concurrent.atomic.LongAdder empty = new java.util.concurrent.atomic.LongAdder();

    static void applied() { if (instance != null) instance.accepted++; }
    static void expired() { if (instance != null) instance.stale++; }

    public static String statistics() {
        var s = instance;
        if (s == null) return "Perception offline";
        return "Combatants " + s.entries.size() + ", cells " + s.cells.size() + ", workers " + s.workers.getCorePoolSize()
                + ", queued batches " + s.workers.getQueue().size() + ", requested " + s.submitted
                + ", steering frames " + s.steering.completed + ", steering vectors " + s.steering.vectors + ", searched " + s.searched.sum() + ", candidates examined " + s.examined.sum()
                + ", empty " + s.empty.sum() + ", acquired " + s.accepted + ", expired " + s.stale + ", deferred " + s.dropped;
    }

    private CombatPerception(Aether plugin) {
        int cpus = Runtime.getRuntime().availableProcessors();
        int paths = Integer.getInteger("papyrus.pathfinding.threads", Math.max(1, cpus / 4));
        int threads = Math.clamp(cpus / 2 - Math.max(1, paths) - 1, 1, 3);
        workers = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(24),
                Thread.ofPlatform().daemon().name("Aether perception ", 1).factory());
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    public static void start(Aether plugin) { instance = new CombatPerception(plugin); }
    public static void stop() {
        if (instance != null) instance.workers.shutdownNow();
        instance = null;
    }

    public static void invalidateDecisions() {
        if (instance != null) instance.generation++;
    }
    static int generation() { return instance == null ? -1 : instance.generation; }

    static net.minecraft.world.phys.Vec3 steering(AetherBaseMob mob, double distance) {
        var s = instance;
        return s == null ? net.minecraft.world.phys.Vec3.ZERO : s.steering.offset(mob, distance, s.generation);
    }

    public static void observe(AetherBaseMob mob) {
        if (instance != null) instance.update(mob, mob.getInstanceScope());
    }

    public static void forget(int id) {
        if (instance != null) instance.remove(id);
    }

    private void remove(int id) {
        Entry old = entries.remove(id);
        if (old == null) return;
        Map<Integer, Actor> members = cells.get(old.cell);
        members.remove(id);
        if (members.isEmpty()) cells.remove(old.cell);
        dirty.add(old.cell);
    }

    private void update(LivingEntity e, String scope) {
        if (!e.isAlive() || e.isRemoved()) {
            remove(e.getId());
            return;
        }
        var team = Spellbook.getInstance().getTeamManager().getTeam(e.getBukkitEntity());
        int teamId = team == null ? 0 : teams.computeIfAbsent(team, ignored -> teams.size() + 1);
        Actor actor = new Actor(e.getId(), e.getClass(), teamId, e.getX(), e.getY(), e.getZ(),
                e.getBbWidth(), e.getBbHeight(), e instanceof AetherBaseMob m && m.getTarget() != null ? m.getTarget().getId() : -1);
        Cell cell = Cell.at(e, scope);
        Entry old = entries.get(actor.id);
        if (old != null && old.cell.equals(cell) && old.actor.equals(actor)) return;
        if (old == null || !old.cell.equals(cell) || old.actor.team != teamId) {
            arrivals.computeIfAbsent(cell, ignored -> new HashMap<>()).put(teamId, MinecraftServer.currentTick);
        }
        if (old != null && !old.cell.equals(cell)) remove(actor.id);
        entries.put(actor.id, new Entry(cell, actor));
        cells.computeIfAbsent(cell, ignored -> new HashMap<>()).put(actor.id, actor);
        dirty.add(cell);
    }

    static CompletableFuture<int[]> request(AetherBaseMob mob, Class<?> type, double range, Set<Integer> rejected) {
        var service = instance;
        if (service == null || !Double.isFinite(range)) return null;
        service.submitted++;
        boolean urgent = mob.getTarget() != null || mob.hurtTime > 0;
        if (service.requestCount >= BATCH * (urgent ? 24 : 21)) {
            service.dropped++;
            return null;
        }
        observe(mob);
        Entry entry = service.entries.get(mob.getId());
        if (entry == null) return null;
        var answer = new CompletableFuture<int[]>();
        (urgent ? service.combatRequests : service.requests).computeIfAbsent(entry.cell, ignored -> new ArrayList<>()).add(new Query(entry, type,
                range, Spellbook.getInstance().isDebug(), Set.copyOf(rejected), answer));
        service.requestCount++;
        return answer;
    }

    public static boolean hostileArrivedNear(AetherBaseMob mob, double range) {
        var s = instance;
        if (s == null || s.arrivals.isEmpty()) return false;
        var source = s.entries.get(mob.getId());
        if (source == null) return false;
        Cell here = source.cell;
        int radius = (int) Math.ceil(range / 16);
        if (radius > 5 || Math.pow(2.0 * radius + 1, 3) > s.arrivals.size()) {
            for (var entry : s.arrivals.entrySet()) {
                if (near(here, entry.getKey(), radius) && hasEnemy(entry.getValue(), source.actor.team)) return true;
            }
        } else {
            for (int x = -radius; x <= radius; x++)
                for (int y = -radius; y <= radius; y++)
                    for (int z = -radius; z <= radius; z++)
                        if (hasEnemy(s.arrivals.get(new Cell(here.world, here.scope, here.x+x, here.y+y, here.z+z)),
                                source.actor.team)) return true;
        }
        return false;
    }

    private static boolean hasEnemy(Map<Integer, Integer> teams, int team) {
        return teams != null && (teams.size() > 1 || !teams.containsKey(team) || Spellbook.getInstance().isDebug());
    }

    private static boolean near(Cell a, Cell b, int r) {
        return a.world.equals(b.world) && Objects.equals(a.scope, b.scope)
                && Math.abs(a.x - b.x) <= r && Math.abs(a.y - b.y) <= r && Math.abs(a.z - b.z) <= r;
    }

    private void tick() {
        int now = MinecraftServer.currentTick;
        arrivals.values().removeIf(teams -> {
            teams.values().removeIf(tick -> now - tick > 2);
            return teams.isEmpty();
        });
        var online = Bukkit.getOnlinePlayers();
        for (var player : online) {
            var handle = ((CraftPlayer) player).getHandle();
            String scope = QxlInstanceScope.getPlayerScope(player);
            players.add(handle.getId());
            update(handle, scope);
        }
        if (players.size() > online.size()) forgetPlayersWhoLeft();
        boolean steer = now % 5 == 0 && steering.ready();
        if (requestCount == 0 && !steer) return;
        for (Cell cell : dirty) {
            var members = cells.get(cell);
            if (members == null) {
                published.remove(cell);
                continue;
            }
            Map<Integer, List<Actor>> groups = new HashMap<>();
            for (Actor a : members.values()) groups.computeIfAbsent(a.team, ignored -> new ArrayList<>()).add(a);
            published.put(cell, groups.entrySet().stream().map(g -> new Group(g.getKey(), List.copyOf(g.getValue()))).toList());
        }
        if (!dirty.isEmpty()) snapshot = Map.copyOf(published);
        dirty.clear();
        var view = snapshot;
        if (steer) steering.submit(view, now, generation, workers);
        List<Query> pending = new ArrayList<>(requestCount);
        combatRequests.values().forEach(pending::addAll);
        combatRequests.clear();
        requests.values().forEach(pending::addAll);
        requests.clear();
        requestCount = 0;
        for (int i = 0; i < pending.size(); i += BATCH) {
            var batch = pending.subList(i, Math.min(i + BATCH, pending.size()));
            try {
                workers.execute(() -> {
                    for (Query q : batch) {
                        if (q.answer.isCancelled() || Thread.currentThread().isInterrupted()) continue;
                        // Also after an Error, or the mob would wait for its answer
                        try { q.answer.complete(search(view, q)); }
                        catch (Throwable ex) { q.answer.completeExceptionally(ex); }
                    }
                });
            } catch (RejectedExecutionException full) {
                dropped += batch.size();
                batch.forEach(q -> q.answer.cancel(false));
            }
        }
    }

    private void forgetPlayersWhoLeft() {
        Set<Integer> online = new HashSet<>();
        for (var player : Bukkit.getOnlinePlayers()) online.add(((CraftPlayer) player).getHandle().getId());
        players.removeIf(id -> {
            if (online.contains(id)) return false;
            remove(id);
            return true;
        });
    }

    private int[] search(Map<Cell, List<Group>> snapshot, Query q) {
        int radius = (int) Math.ceil(q.range / 16);
        Cell center = q.origin.cell;
        var best = new Shortlist(q);
        if (radius > 5 || Math.pow(2.0 * radius + 1, 3) > snapshot.size()) {
            snapshot.forEach((cell, groups) -> { if (near(center, cell, radius)) best.visit(groups); });
        } else {
            for (int x = -radius; x <= radius; x++)
                for (int y = -radius; y <= radius; y++)
                    for (int z = -radius; z <= radius; z++)
                        best.visit(snapshot.get(new Cell(center.world, center.scope, center.x+x, center.y+y, center.z+z)));
        }
        examined.add(best.visited);
        searched.increment();
        if (best.size == 0) empty.increment();
        return Arrays.copyOf(best.ids, best.size);
    }

    private static final class Shortlist {
        final Query query;
        final int[] ids = new int[8];
        final double[] distances = new double[8];
        int size;
        int visited;

        Shortlist(Query query) { this.query = query; }

        void visit(List<Group> groups) {
            if (groups == null) return;
            Actor self = query.origin.actor;
            for (Group group : groups) {
                if (!query.debug && group.team == self.team) continue;
                visited += group.members.size();
                for (Actor a : group.members) {
                    if (a.id == self.id || !query.type.isAssignableFrom(a.type) || query.rejected.contains(a.id)) continue;
                    double x = a.x-self.x, y = a.y-self.y, z = a.z-self.z;
                    double distance = x*x+y*y+z*z;
                    if (distance > query.range*query.range || size == ids.length && distance >= distances[size-1]) continue;
                    int i = Math.min(size, ids.length-1);
                    while (i > 0 && distances[i-1] > distance) {
                        ids[i] = ids[i-1];
                        distances[i] = distances[i-1];
                        i--;
                    }
                    ids[i] = a.id;
                    distances[i] = distance;
                    if (size < ids.length) size++;
                }
            }
        }
    }
}
