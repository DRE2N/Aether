package de.erethon.aether.spawning;

import de.erethon.aether.Aether;
import de.erethon.aether.ai.tactics.Squad;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.CreatureManager;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.hephaestus.utils.HRandom;
import de.erethon.questsxl.livingworld.QEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.scheduler.BukkitTask;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import de.erethon.aether.ai.goals.TowardsHomeGoal;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.lang.reflect.InvocationTargetException;
import java.util.*;

public class AESpawner {

    private static final Set<String> SETTINGS = Set.of("id", "isTicking", "loc", "radius", "radiusY", "mobsPerSpawn", "chance", "maxMobs",
            "maxMobsRange", "maxMobsRangeY", "cooldown", "activationRange", "waveSize", "waveCooldown", "minLevel", "maxLevel");

    private record Owner(String spawner, String instanceScope) {
    }

    /**
     * The mobs of every spawner that are still around, by its ID and their instance. A spawner is created anew on every
     * reload and for every scripted wave, while its mobs stay. One that forgot them would fill up a second time.
     */
    private static final Map<Owner, Set<AetherBaseMob>> SPAWNED = new HashMap<>();

    private final Aether plugin = Aether.getInstance();
    private final CreatureManager creatureManager = plugin.getCreatureManager();
    private final ConfigurationSection config;

    private String id;

    // Wave config/state
    private int waveCooldown = 20 * 60; // ticks between waves
    private int waveSize = 1;           // how many mobs per wave
    private boolean inWave = false;
    private int remainingInWave = 0;
    private int nextIntraTick = 0;      // next tick at which we may spawn within a wave
    private int nextWaveTick = 0;       // next tick at which we may start a wave

    private int lastMobCount = 0;

    // Spawning config/state
    private NPCData npcData = null;
    private Location centerLocation;
    private int radius = 16;
    private int radiusY = 4; // Mainly used to prevent spawning on roofs, trees, etc.
    private int mobsPerSpawn = 1;
    private double probability = 1.00;
    private int maxMobs = 5;
    // Not used for counting anymore. Still read, as the files and the command have them
    private int maxMobsRange = 32;
    private int maxMobsRangeY = 16;
    private int cooldown = 5; // intra-spawn cooldown (ticks) within a wave
    private int activationRange = 32;
    private boolean isTicking = true;
    private int minLevel = -1;
    private int maxLevel = -1;

    // Weighted mob selection
    private final Map<String, Squad> squads = new HashMap<>();
    private final Map<String, Integer> weightedIds = new LinkedHashMap<>();
    private final Map<String, NPCData> npcCache = new HashMap<>();
    private final Set<String> entityIDs = new HashSet<>();

    // Papyrus identifier for counting existing mobs of this spawner's type
    private String entityID;

    public AESpawner(ConfigurationSection config, String id) {
        this.config = config;
        this.id = id;
        load();
    }

    public void spawn() {
        spawn(null);
    }

    public void startEventWave(QEvent event) {
        var scope = event.getStageTasks();
        if (scope == null || scope.isClosed()) return;
        // A scripted wave has its own counters and cannot take over a world spawner's wave.
        AESpawner wave = new AESpawner(config, id);
        AtomicReference<BukkitTask> task = new AtomicReference<>();
        task.set(scope.repeating(() -> {
            wave.spawn(event);
            if (!wave.inWave) task.get().cancel();
        }, 0L, 1L));
    }

    private void spawn(QEvent event) {
        if (centerLocation.getWorld() == null || !centerLocation.isChunkLoaded()) {
            return;
        }
        if (weightedIds.isEmpty()) {
            return;
        }
        int now = Bukkit.getCurrentTick();
        // If not actively spawning a wave, consider starting one
        if (!inWave) {
            if (now < nextWaveTick) {
                return;
            }
            if (!hasPlayersNearby()) {
                nextWaveTick = now + 200; // retry in ~10s to avoid per-tick checks
                return;
            }
            if (Math.random() > probability) {
                nextWaveTick = now + waveCooldown;
                return;
            }
            // Capacity check before starting a wave
            if (!entityIDs.isEmpty()) {
                Set<String> scopes = QxlInstanceScope.getActiveScopesNear(centerLocation, activationRange);
                List<String> targetScopes = scopes.isEmpty()
                        ? Collections.singletonList(null)
                        : new ArrayList<>(scopes);
                int nearby = targetScopes.stream().mapToInt(this::countLivingMobs).max().orElse(0);
                if (targetScopes.stream().allMatch(scope -> countLivingMobs(scope) >= maxMobs)) {
                    nextWaveTick = now + waveCooldown;
                    return;
                }
                lastMobCount = nearby;
            }
            // Start new wave
            inWave = true;
            remainingInWave = Math.max(1, waveSize);
            nextIntraTick = now; // spawn first mob immediately
        }

        if (now < nextIntraTick) {
            return;
        }
        // Spectators and builders do not keep a wave going either
        if (!hasPlayersNearby()) {
            endWave(now);
            return;
        }
        if (!entityIDs.isEmpty()) {
            lastMobCount = countLivingMobs(null);
        }

        // Attempt to spawn exactly one mob per intra cooldown
        Location loc = pickSpawnLocation();
        if (loc == null) {
            nextIntraTick = now + cooldown;
            return;
        }
        String chosenId;
        try {
            chosenId = HRandom.selectWeightedRandomValue(weightedIds, null);
        } catch (Throwable t) {
            List<String> keys = new ArrayList<>(weightedIds.keySet());
            chosenId = keys.get(new Random().nextInt(keys.size()));
        }
        NPCData chosen = npcCache.get(chosenId);
        if (chosen == null) {
            nextIntraTick = now + cooldown;
            return;
        }
        if (event == null && EncounterSpawnPlacement.isHostile(chosen) && DeadLandsGuard.preventsSpawn(loc)) {
            nextIntraTick = now + Math.max(20, cooldown);
            return;
        }
        Class<? extends AetherBaseMob> toSpawn = chosen.getEntityClass();
        Set<String> activeScopes = QxlInstanceScope.getActiveScopesNear(loc, activationRange);
        List<String> targetScopes = activeScopes.isEmpty()
                ? Collections.singletonList(null)
                : activeScopes.stream().filter(scope -> countLivingMobs(scope) < maxMobs).toList();
        if (targetScopes.isEmpty()) {
            endWave(now);
            return;
        }
        try {
            for (String instanceScope : targetScopes) {
                spawnMob(toSpawn, chosen, loc, instanceScope, event);
            }
        } catch (Exception e) {
            Aether.log("Spawner " + id + " failed to spawn mob: " + e.getMessage());
            e.printStackTrace();
            endWave(now);
            return;
        }

        remainingInWave--;
        if (remainingInWave <= 0) {
            endWave(now);
        } else {
            nextIntraTick = now + cooldown;
        }
    }

    private void spawnMob(Class<? extends AetherBaseMob> toSpawn, NPCData chosen, Location location,
                          String instanceScope, QEvent event) throws ReflectiveOperationException {
        AetherBaseMob activeNPC;
        if (minLevel != -1 && maxLevel != -1) {
            int level = minLevel == maxLevel
                    ? minLevel
                    : minLevel + new Random().nextInt(maxLevel - minLevel + 1);
            activeNPC = toSpawn.getConstructor(NPCData.class, World.class, Integer.class)
                    .newInstance(chosen, location.getWorld(), level);
        } else {
            activeNPC = toSpawn.getConstructor(NPCData.class, World.class)
                    .newInstance(chosen, location.getWorld());
        }
        activeNPC.setPos(location.getX(), location.getY(), location.getZ());
        activeNPC.setInstanceScope(instanceScope);
        activeNPC.spawnReason = CreatureSpawnEvent.SpawnReason.SPAWNER;
        if (event != null && !activeNPC.attachToEvent(event)) {
            activeNPC.discard(); // Or its model would stay around
            return;
        }
        activeNPC.addToWorld();
        if (activeNPC.isRemoved()) return; // It refused to spawn
        if (activeNPC.getBukkitEntity().isValid()) {
            SPAWNED.computeIfAbsent(new Owner(id, instanceScope), ignored -> Collections.newSetFromMap(new WeakHashMap<>())).add(activeNPC);
        }
        BlockPos bp = new BlockPos(centerLocation.getBlockX(), centerLocation.getBlockY(),
                centerLocation.getBlockZ());
        activeNPC.setHomeTo(bp, radius);
        squads.computeIfAbsent(String.valueOf(instanceScope), ignored -> new Squad(true)).add(activeNPC);
        activeNPC.persistenceRequired = false;
        activeNPC.persist = false;
        activeNPC.getGoalSelector().addGoal(7, new TowardsHomeGoal(activeNPC, 0.15));
    }

    /**
     * Its own mobs, wherever they are. Counting those of its kind around the center would miss everything that spawns
     * further out than that, and such a spawner would never stop.
     */
    private int countLivingMobs(String instanceScope) {
        Owner owner = new Owner(id, instanceScope);
        Set<AetherBaseMob> mobs = SPAWNED.get(owner);
        if (mobs == null) return 0;
        mobs.removeIf(mob -> !mob.isAlive() || mob.isRemoved());
        if (mobs.isEmpty()) SPAWNED.remove(owner);
        return mobs.size();
    }

    private boolean hasPlayersNearby() {
        return !centerLocation.getNearbyPlayers(activationRange, p -> p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE).isEmpty();
    }

    private void endWave(int now) {
        inWave = false;
        remainingInWave = 0;
        nextIntraTick = 0;
        nextWaveTick = now + waveCooldown;
    }

    private Location pickSpawnLocation() {
        Random random = new Random();
        int attempts = 6;
        while (attempts-- > 0) {
            int nx = centerLocation.getBlockX() - radius + random.nextInt(radius * 2 + 1);
            int nz = centerLocation.getBlockZ() - radius + random.nextInt(radius * 2 + 1);

            if (!centerLocation.getWorld().isChunkLoaded(nx >> 4, nz >> 4)) continue;
            Location highestBlock = centerLocation.getWorld().getHighestBlockAt(nx, nz, HeightMap.MOTION_BLOCKING).getLocation();
            if (highestBlock.getY() > centerLocation.getBlockY() + radiusY) {
                continue;
            }
            if (highestBlock.getY() < centerLocation.getBlockY() - radiusY) {
                continue;
            }
            return highestBlock.add(0, 1, 0);
        }
        return null;
    }

    public Location getCenterLocation() {
        return centerLocation;
    }

    public boolean isTicking() {
        return isTicking;
    }

    public String getId() {
        return id;
    }

    public int getRadius() {
        return radius;
    }

    public String getEntityID() {
        // Backwards compatibility: return an arbitrary id if present
        return entityIDs.stream().findFirst().orElse(entityID);
    }

    public Set<String> getEntityIDs() {
        return Collections.unmodifiableSet(entityIDs);
    }

    public String getEntityIDsString() {
        return String.join(",", entityIDs);
    }

    public int getRadiusY() {
        return radiusY;
    }

    public int getMobsPerSpawn() {
        return mobsPerSpawn;
    }

    public double getProbability() {
        return probability;
    }

    public int getMaxMobs() {
        return maxMobs;
    }

    public int getMaxMobsRange() {
        return maxMobsRange;
    }

    public int getMaxMobsRangeY() {
        return maxMobsRangeY;
    }

    public int getCooldown() {
        return cooldown;
    }

    public int getActivationRange() {
        return activationRange;
    }

    public int getMinLevel() {
        return minLevel;
    }

    public int getMaxLevel() {
        return maxLevel;
    }

    public int getWaveCooldown() {
        return waveCooldown;
    }

    public int getWaveSize() {
        return waveSize;
    }

    public boolean isInWave() {
        return inWave;
    }

    public int getRemainingInWave() {
        return remainingInWave;
    }

    public int getNextWaveTick() {
        return nextWaveTick;
    }

    public int getNextIntraTick() {
        return nextIntraTick;
    }

    public int getLastMobCount() {
        return lastMobCount;
    }

    private void load() {
        // comma-separated id string with optional weights (e.g., "bandit;70, marksman;30" or "bandit:70,marksman:30").
        weightedIds.clear();
        npcCache.clear();
        entityIDs.clear();
        // A misspelt setting would silently keep its default
        for (String key : config.getKeys(false)) {
            if (SETTINGS.contains(key)) continue;
            String meant = SETTINGS.stream().filter(key::equalsIgnoreCase).findFirst().orElse(null);
            Aether.addException("Spawner:" + id, "Unknown setting '" + key + "' in spawner", "It has no effect. "
                    + (meant != null ? "Write it as " + meant : "Known settings: " + String.join(", ", new TreeSet<>(SETTINGS))), null);
        }
        String rawId = config.getString("id");
        if (rawId != null && !rawId.isBlank()) {
            String[] parts = rawId.split(",");
            for (String p : parts) {
                String token = p.trim();
                if (token.isEmpty()) continue;
                String idStr = token;
                int weight = 100;
                int sep = token.indexOf(';');
                if (sep < 0) sep = token.indexOf(':');
                if (sep > 0 && sep < token.length() - 1) {
                    idStr = token.substring(0, sep).trim();
                    try {
                        weight = Integer.parseInt(token.substring(sep + 1).trim());
                    } catch (NumberFormatException ignored) {}
                }
                if (idStr.isEmpty()) continue;
                weightedIds.put(idStr, weight);
            }
        }
        if (weightedIds.isEmpty()) {
            String single = config.getString("id");
            if (single != null && !single.isBlank()) {
                weightedIds.put(single.trim(), 100);
            }
        }
        for (Map.Entry<String, Integer> entry : weightedIds.entrySet()) {
            String mobId = entry.getKey();
            NPCData data = creatureManager.getByID(mobId);
            if (data == null) {
                Aether.addException("Spawner:" + id, "Unknown NPC id '" + mobId + "' in spawner", "Ensure the NPC id exists", null);
                continue;
            }
            npcCache.put(mobId, data);
            entityIDs.add(mobId);
        }
        npcData = npcCache.values().stream().findFirst().orElse(null);
        if (npcData != null) {
            entityID = npcData.getID();
        }

        World world = Bukkit.getWorld(config.getString("loc.world", "Erethon"));
        int x = config.getInt("loc.x", 0);
        int y = config.getInt("loc.y", 64);
        int z = config.getInt("loc.z", 0);
        isTicking = config.getBoolean("isTicking", true);
        centerLocation = new Location(world, x, y, z);
        Aether.getInstance().getLogger().fine("Loaded spawner " + config.getName() + " at " + centerLocation);
        radius = config.getInt("radius", 16);
        radiusY = config.getInt("radiusY", 4);
        mobsPerSpawn = config.getInt("mobsPerSpawn", 1);
        probability = config.getDouble("chance", 1.00);
        maxMobs = config.getInt("maxMobs", 10);
        maxMobsRange = config.getInt("maxMobsRange", 16);
        maxMobsRangeY = config.getInt("maxMobsRangeY", 8);
        cooldown = config.getInt("cooldown", 30); // intra-spawn cooldown (ticks)
        activationRange = config.getInt("activationRange", 32);
        // Waves
        waveSize = config.getInt("waveSize", mobsPerSpawn);
        waveCooldown = config.getInt("waveCooldown", 20 * 60);
        // Levels
        minLevel = config.getInt("minLevel", -1);
        maxLevel = config.getInt("maxLevel", -1);
    }
}
