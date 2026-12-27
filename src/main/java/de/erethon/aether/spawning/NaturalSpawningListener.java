package de.erethon.aether.spawning;

import com.destroystokyo.paper.event.entity.PreCreatureSpawnEvent;
import de.erethon.aether.Aether;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.factions.Factions;
import de.erethon.factions.region.PvERegion;
import de.erethon.factions.region.Region;
import de.erethon.factions.region.RegionManager;
import de.erethon.factions.region.RegionMode;
import de.erethon.factions.region.living.LivingRegions;
import de.erethon.papyrus.events.MobSpawnFinalizedEvent;
import de.erethon.papyrus.events.MobSpawnForBiomeEvent;
import de.erethon.papyrus.events.PreCategorySpawnEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftEntityType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;

import java.util.HashMap;
import java.util.Optional;
import java.util.Random;

public class NaturalSpawningListener implements Listener {

    private final Aether plugin = Aether.getInstance();
    private final Factions factions = Factions.get();
    private final RegionManager regionManager = factions.getRegionManager();
    private final MobSpawnConfig spawnConfig;
    private final NaturalEncounterSpawner encounters = new NaturalEncounterSpawner(plugin, regionManager);

    // Cache some values
    private final HashMap<Holder<Biome>, WeightedList<MobSpawnSettings.SpawnerData>> spawnerDataCache = new HashMap<>();
    private final HashMap<Holder<Biome>, WeightedList<NPCData>> npcDataCache = new HashMap<>();
    private final HashMap<String, WeightedList<MobSpawnSettings.SpawnerData>> regionPlaceholderCache = new HashMap<>();
    private final HashMap<Region, WeightedList<NPCData>> regionNpcDataCache = new HashMap<>();

    /** Only one of this many spawns happens in a living region, so that it takes a while until new monsters come. */
    private static final int LIVING_SPAWN_RARITY = 8;

    private final Random random = new Random();

    public NaturalSpawningListener(MobSpawnConfig spawnConfig) {
        this.spawnConfig = spawnConfig;
    }

    @EventHandler(ignoreCancelled = true)
    private void onFinalizeSpawn(MobSpawnFinalizedEvent event) {
        if (event.getMobCategory() != MobCategory.MONSTER) {
            return;
        }
        Location loc = new Location(event.getLevel().getWorld(), event.getPos().getX(), event.getPos().getY(), event.getPos().getZ());
        Region region = regionManager.getRegionByLocation(loc);
        Holder<Biome> biome = event.getLevel().getBiome(event.getPos());

        WeightedList<NPCData> pool = region == null ? WeightedList.of() : getRegionNpcData(region);
        NPCData data = selectMatchingMob(pool, event.getMobCategory(), event.getLevel().getRandom());
        if (data == null) {
            pool = getBiomeNpcData(biome);
            data = selectMatchingMob(pool, event.getMobCategory(), event.getLevel().getRandom());
        }
        NPCData enemy = selectEnemy(region);
        if (enemy != null) data = enemy;
        if (data == null) {
            return;
        }

        Mob currentMob = event.getMob();
        int mobLevel = selectRegionLevel(region);
        try {
            AetherBaseMob activeNPC = createMob(event.getLevel(), data, mobLevel);
            activeNPC.snapTo(currentMob.position(), currentMob.getYRot(), currentMob.getXRot());
            if (!event.getLevel().noCollision(activeNPC) || !activeNPC.checkSpawnObstruction(event.getLevel())) {
                event.setCancelled(true);
                activeNPC.discard();
                return;
            }
            activeNPC.applyRelativeHome();
            event.setMob(activeNPC);
            if (!activeNPC.isRemoved()) {
                encounters.tryPlan(event.getLevel(), activeNPC, region, pool, mobLevel);
            }
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().warning("Failed to spawn custom mob " + data.getID() + ": " + e.getMessage());
        }
    }

    /** In a region that enemies are taking over, more and more of the monsters are theirs. */
    private NPCData selectEnemy(Region region) {
        LivingRegions living = region == null ? null : factions.getLivingRegions();
        if (living == null || random.nextDouble() >= living.enemyShare(region)) return null;
        String id = living.enemy(region);
        return id == null ? null : plugin.getCreatureManager().getByID(id);
    }

    static AetherBaseMob createMob(ServerLevel level, NPCData data, int mobLevel)
            throws ReflectiveOperationException {
        Class<? extends AetherBaseMob> type = data.getEntityClass();
        World world = level.getWorld();
        AetherBaseMob mob = mobLevel == -1
                ? type.getConstructor(NPCData.class, World.class).newInstance(data, world)
                : type.getConstructor(NPCData.class, World.class, Integer.class).newInstance(data, world, mobLevel);
        mob.spawnReason = CreatureSpawnEvent.SpawnReason.NATURAL;
        return mob;
    }

    @EventHandler(ignoreCancelled = true)
    private void onPreCreatureSpawn(PreCreatureSpawnEvent event) {
        if (event.getReason() != CreatureSpawnEvent.SpawnReason.NATURAL
                || CraftEntityType.bukkitToMinecraft(event.getType()).getCategory() != MobCategory.MONSTER) {
            return;
        }
        Location location = event.getSpawnLocation();
        Region region = regionManager.getRegionByLocation(location);
        BlockPos pos = BlockPos.containing(location.getX(), location.getY(), location.getZ());
        ServerLevel level = ((CraftWorld) location.getWorld()).getHandle();
        if ((region != null && (region.getMode() == RegionMode.SAFE_ZONE || region.getMode() == RegionMode.PVP))
                || DeadLandsGuard.preventsSpawn(location)
                || !encounters.allowsNaturalSpawn(level, pos)
                || isLiving(region) && (random.nextInt(LIVING_SPAWN_RARITY) != 0 || EncounterSpawnPlacement.isCrowded(level, pos))) {
            event.setCancelled(true);
        }
    }

    private boolean isLiving(Region region) {
        LivingRegions living = factions.getLivingRegions();
        return living != null && living.isActive(region);
    }

    private WeightedList<NPCData> getRegionNpcData(Region region) {
        if (!regionNpcDataCache.containsKey(region)) {
            regionNpcDataCache.put(region, buildNpcDataList(spawnConfig.getSpawnsForRegion(region.getName())));
        }
        return regionNpcDataCache.get(region);
    }

    private WeightedList<NPCData> getBiomeNpcData(Holder<Biome> biome) {
        if (!npcDataCache.containsKey(biome)) {
            npcDataCache.put(biome, buildNpcDataList(spawnConfig.getSpawnsForBiome(biome)));
        }
        return npcDataCache.get(biome);
    }

    private WeightedList<NPCData> buildNpcDataList(WeightedList<String> configuredMobs) {
        WeightedList.Builder<NPCData> builder = WeightedList.builder();
        for (var entry : configuredMobs.unwrap()) {
            NPCData npcData = plugin.getCreatureManager().getByID(entry.value());
            if (npcData != null) {
                builder.add(npcData, entry.weight());
            }
        }
        return builder.build();
    }

    private NPCData selectMatchingMob(WeightedList<NPCData> npcDataList, MobCategory mobCategory, RandomSource randomSource) {
        if (npcDataList.isEmpty()) {
            return null;
        }
        WeightedList.Builder<NPCData> builder = WeightedList.builder();
        for (var entry : npcDataList.unwrap()) {
            NPCData npcData = entry.value();
            if (npcData.getMobCategoryOverride() == mobCategory) {
                builder.add(npcData, entry.weight());
            }
        }
        WeightedList<NPCData> matchingMobs = builder.build();
        if (matchingMobs.isEmpty()) {
            return null;
        }
        Optional<NPCData> selected = matchingMobs.getRandom(randomSource);
        return selected.orElse(null);
    }

    private int selectRegionLevel(Region region) {
        if (!(region instanceof PvERegion pveRegion)) {
            return -1;
        }
        int lowerLevelBound = pveRegion.getLowerLevelBound();
        int upperLevelBound = pveRegion.getUpperLevelBound();
        if (lowerLevelBound == -1 || upperLevelBound == -1 || upperLevelBound <= lowerLevelBound) {
            return -1;
        }
        return random.nextInt(lowerLevelBound, upperLevelBound + 1);
    }

    private WeightedList<MobSpawnSettings.SpawnerData> buildPlaceholderSpawns(WeightedList<String> customSpawns, MobCategory mobCategory) {
        WeightedList.Builder<MobSpawnSettings.SpawnerData> placeholderBuilder = WeightedList.builder();
        for (var weightedEntry : customSpawns.unwrap()) {
            NPCData npcData = plugin.getCreatureManager().getByID(weightedEntry.value());
            if (npcData == null || npcData.getMobCategoryOverride() != mobCategory) {
                continue;
            }
            MobSpawnSettings.SpawnerData placeholder = new MobSpawnSettings.SpawnerData(npcData.getNaturalSpawnType(), net.minecraft.util.valueproviders.ConstantInt.of(1));
            placeholderBuilder.add(placeholder, weightedEntry.weight());
        }
        return placeholderBuilder.build();
    }

    @EventHandler
    public void onMobSpawnForBiome(MobSpawnForBiomeEvent event) {
        if (event.getMobCategory() != MobCategory.MONSTER) {
            return;
        }
        Location loc = new Location(event.getLevel().getWorld(), event.getPos().getX(), event.getPos().getY(), event.getPos().getZ());
        Region region = regionManager.getRegionByLocation(loc);
        if (region != null) {
            WeightedList<MobSpawnSettings.SpawnerData> regionPlaceholders = regionPlaceholderCache.computeIfAbsent(
                    region.getName(), name -> buildPlaceholderSpawns(spawnConfig.getSpawnsForRegion(name), MobCategory.MONSTER));
            if (!regionPlaceholders.isEmpty()) {
                event.setSpawnerData(regionPlaceholders);
                return;
            }
        }

        Holder<Biome> biome = event.getLevel().getBiome(event.getPos());
        if (spawnerDataCache.containsKey(biome)) {
            event.setSpawnerData(spawnerDataCache.get(biome));
            return;
        }

        WeightedList<MobSpawnSettings.SpawnerData> biomePlaceholders = buildPlaceholderSpawns(spawnConfig.getSpawnsForBiome(biome), event.getMobCategory());
        if (biomePlaceholders.isEmpty()) {
            return;
        }
        event.setSpawnerData(biomePlaceholders);
        spawnerDataCache.put(biome, biomePlaceholders);
    }

    @EventHandler
    private void onSpawnForCategory(PreCategorySpawnEvent event) {
        // Abort mob spawning if no custom spawns are defined for the biome and region
        if (event.getMobCategory() != MobCategory.MONSTER) {
            return; // Only interfere with monster spawning
        }
        Location loc = new Location(event.getLevel().getWorld(), event.getPos().getX(), event.getPos().getY(), event.getPos().getZ());
        Region region = regionManager.getRegionByLocation(loc);

        if (DeadLandsGuard.preventsSpawn(loc)) {
            event.setShouldAbortVanillaLogic(true);
            return;
        }

        double spawnChance;
        boolean hasCustomSpawns;

        if (region != null) {
            if (region.getMode() == RegionMode.SAFE_ZONE || region.getMode() == RegionMode.PVP) {
                event.setShouldAbortVanillaLogic(true);
                return; // No mob spawning in safe zones and PvP zones
            }

            spawnChance = spawnConfig.getRegionSpawnChance(region.getName());
            WeightedList<String> regionMobs = spawnConfig.getSpawnsForRegion(region.getName());
            WeightedList<String> biomeMobs = spawnConfig.getSpawnsForBiome(event.getLevel().getBiome(event.getPos()));
            hasCustomSpawns = !regionMobs.isEmpty() || !biomeMobs.isEmpty();

            // If no region-specific spawn chance is set, fall back to biome spawn chance
            if (spawnChance == 1.0) {
                spawnChance = spawnConfig.getBiomeSpawnChance(event.getLevel().getBiome(event.getPos()));
            }
        } else {
            spawnChance = spawnConfig.getBiomeSpawnChance(event.getLevel().getBiome(event.getPos()));
            WeightedList<String> biomeMobs = spawnConfig.getSpawnsForBiome(event.getLevel().getBiome(event.getPos()));
            hasCustomSpawns = !biomeMobs.isEmpty();
        }

        // Apply spawn chance - abort if chance check fails
        if (spawnChance < 1.0 && random.nextDouble() > spawnChance) {
            event.setShouldAbortVanillaLogic(true);
            return;
        }

        if (region != null) {
            WeightedList<String> regionMobs = spawnConfig.getSpawnsForRegion(region.getName());
            WeightedList<String> biomeMobs = spawnConfig.getSpawnsForBiome(event.getLevel().getBiome(event.getPos()));
            if (regionMobs.isEmpty() && biomeMobs.isEmpty()) {
                event.setShouldAbortVanillaLogic(true);
            }
            return;
        }

        if (!hasCustomSpawns) {
            event.setShouldAbortVanillaLogic(true);
        }
    }
}
