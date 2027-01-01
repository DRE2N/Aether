package de.erethon.aether.spawning;

import de.erethon.aether.Aether;
import de.erethon.aether.ai.tactics.Squad;
import de.erethon.aether.ai.tactics.Technique;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.creature.boss.AbstractAetherBoss;
import de.erethon.aether.qxl.LeaderTraits;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.factions.Factions;
import de.erethon.factions.region.PvERegion;
import de.erethon.factions.region.Region;
import de.erethon.factions.region.RegionMode;
import de.erethon.factions.region.living.LeaderTrait;
import de.erethon.factions.region.living.LivingRegions;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.function.Supplier;

/**
 * Monsters of regions and biomes live in small camps. The world is divided into cells with at most one camp each, always
 * at the same place. A camp appears when players come closer, stays together, and comes back a while after it was cleared.
 * Biomes that lie underground have camps of their own in their caves, below those on the surface.
 */
public final class MobCamps {

    private static final int CELL = 64;
    /** Camps keep this distance from the border of their cell, so that those of neighbors do not touch. */
    private static final int CELL_MARGIN = 16;
    private static final int PLACE_ATTEMPTS = 24;
    private static final int LOOKUPS_PER_RUN = 2;
    private static final int LOOKUP_AGAIN_TICKS = 20 * 60 * 10;

    private static final int APPEAR_DISTANCE = 64;
    private static final int KEEP_DISTANCE = 96;
    /** Nothing appears right in front of a player. */
    private static final int MIN_PLAYER_DISTANCE = 24;
    private static final int MAX_HEIGHT_DIFFERENCE = 32;
    private static final int RETURN_TICKS = 20 * 120;
    private static final int EVENT_DISTANCE = 32;

    private static final int MIN_SIZE = 3;
    private static final int MAX_SIZE = 5;
    private static final float LARGE_MOB_WIDTH = 1.2f;
    private static final int CAMP_RADIUS = 5;
    private static final int HOME_RADIUS = 8;

    private static final int GROUND_RADIUS = 5;
    private static final int MAX_STEP = 3;
    private static final int BUILDING_DISTANCE = 24;

    /** Somebody who is that far below the surface is in a cave. */
    private static final int CAVE_DEPTH = 8;
    private static final int CAVE_HEIGHT = 3;
    private static final int CAVE_SEED = 7919;

    private enum Ground { NATURAL, PLANT, WATER, BUILT }

    private static final int LEADER_LEVEL = 3;
    private static final double LEADER_CHANCE = 0.5;
    private static final double LEADER_SIZE = 1.15;
    private static final double LEADER_HEALTH = 1.3;
    private static final int TECHNIQUE_LEVEL = 4;
    private static final double TECHNIQUE_CHANCE = 0.75;
    private static final int HELPER_LEVEL = 6;
    private static final int HELPERS = 2;
    /** Those who fight together well need less health, or every small fight would take long. */
    private static final int TEAMWORK_LEVEL = 6;
    private static final double TEAMWORK_HEALTH = 0.85;
    private static final int COMPOSITION_ATTEMPTS = 12;
    private static final NamespacedKey CAMP_STRENGTH = new NamespacedKey("aether", "camp_strength");

    private record Cell(ServerLevel level, int x, int z, boolean cave) {
    }

    /** A player around whom camps may appear. */
    private record Visitor(ServerLevel level, ServerPlayer player) {
    }

    private static final class Slot {
        private final NPCData data;
        private AetherBaseMob mob;
        /** Null for everybody but the leader. */
        private LeaderTrait trait;

        private Slot(NPCData data) {
            this.data = data;
        }
    }

    private static final class Camp {
        /** Null if there is no room for a camp in the cell. */
        private BlockPos center;
        private int lookupAt;
        private int returnAt;
        private List<Slot> slots = List.of();
        private final Squad squad = new Squad(true);
        /** Archers that the leader called. They do not come back. */
        private final List<AetherBaseMob> helpers = new ArrayList<>();
        private NPCData helper;
        private Runnable leaderCheck;
        private boolean wantsTechnique;

        private boolean isEmpty() {
            return slots.stream().allMatch(slot -> slot.mob == null);
        }
    }

    private final Aether plugin;
    private final Factions factions = Factions.get();
    private final MobSpawnConfig config;
    private final Random random = new Random();
    private final Map<Cell, Camp> camps = new HashMap<>();
    private final BukkitTask task;
    private boolean full;
    /** Whose turn it is to have a cell looked up. */
    private int lookupCursor;

    /** How many mobs of camps there may be at once on the whole server, or 0 for as many as there are places. */
    private final int maxMobs;

    public MobCamps(Aether plugin, MobSpawnConfig config) {
        this.plugin = plugin;
        maxMobs = plugin.getConfig().getInt("maxCampMobs", 0);
        this.config = config;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::run, 20, 20);
    }

    /** Removes all camps and their monsters. */
    public void stop() {
        task.cancel();
        for (Camp camp : camps.values()) {
            for (Slot slot : camp.slots) {
                if (slot.mob != null && !slot.mob.isRemoved()) slot.mob.discard();
            }
            dismissHelpers(camp);
        }
        camps.clear();
    }

    /** The places of all known camps around a location. */
    public List<Location> campsNear(Location location, double distance) {
        ServerLevel level = ((CraftWorld) location.getWorld()).getHandle();
        return camps.entrySet().stream()
                .filter(entry -> entry.getKey().level() == level && entry.getValue().center != null && !entry.getValue().slots.isEmpty())
                .map(entry -> toLocation(level, entry.getValue().center))
                .filter(place -> place.distanceSquared(location) <= distance * distance).toList();
    }

    /** The next camp of the same kind that is not fighting, for somebody who runs for help. */
    public Squad helpFor(AetherBaseMob mob, double distance) {
        return camps.values().stream().filter(camp -> camp.center != null && camp.squad != mob.getSquad() && !camp.isEmpty()
                        && mob.position().closerThan(Vec3.atBottomCenterOf(camp.center), distance)
                        && camp.squad.members().stream().allMatch(member -> member.getTarget() == null && member.level() == mob.level()
                        && Objects.equals(member.getCombatFactionId(), mob.getCombatFactionId())))
                .min(Comparator.comparingDouble(camp -> mob.position().distanceToSqr(Vec3.atBottomCenterOf(camp.center)))).map(camp -> camp.squad).orElse(null);
    }

    private static void dismissHelpers(Camp camp) {
        for (AetherBaseMob helper : camp.helpers) {
            if (!helper.isRemoved()) helper.discard();
        }
        camp.helpers.clear();
    }

    private void run() {
        int now = MinecraftServer.currentTick;
        Map<ServerLevel, List<ServerPlayer>> players = new HashMap<>();
        List<Visitor> visitors = new ArrayList<>();
        for (ServerLevel level : MinecraftServer.getServer().getAllLevels()) {
            if (!level.isSpawningMonsters() || level.getDifficulty() == Difficulty.PEACEFUL) continue;
            List<ServerPlayer> present = level.players().stream().filter(player -> player.isAlive() && !player.isSpectator() && !player.isCreative()
                    && QxlInstanceScope.getPlayerScope(player.getBukkitEntity()) == null).toList();
            if (!present.isEmpty()) players.put(level, present);
            for (ServerPlayer player : present) visitors.add(new Visitor(level, player));
        }
        // Players take turns, beginning after the one who was served last. Otherwise those at the front of the list would
        // use up all lookups, and nobody else would ever find a camp.
        int lookups = LOOKUPS_PER_RUN;
        int size = visitors.size();
        int start = size == 0 ? 0 : lookupCursor % size;
        for (int i = 0, idle = 0; lookups > 0 && idle < size; i++) {
            int index = (start + i) % size;
            if (lookUp(visitors.get(index), now)) {
                lookups--;
                idle = 0;
                lookupCursor = index + 1;
            } else {
                idle++;
            }
        }
        full = maxMobs > 0 && countMobs() >= maxMobs;
        camps.entrySet().removeIf(entry -> !update(entry.getKey(), entry.getValue(), players.getOrDefault(entry.getKey().level(), List.of()), now));
    }

    /** @return whether one of the cells around the player still had to be looked at, which was done then */
    private boolean lookUp(Visitor visitor, int now) {
        ServerLevel level = visitor.level();
        ServerPlayer player = visitor.player();
        boolean cave = config.hasUnderground() && player.getBlockY() < top(level, player.getBlockX(), player.getBlockZ()) - CAVE_DEPTH;
        int minX = Math.floorDiv(player.getBlockX() - APPEAR_DISTANCE, CELL);
        int maxX = Math.floorDiv(player.getBlockX() + APPEAR_DISTANCE, CELL);
        int minZ = Math.floorDiv(player.getBlockZ() - APPEAR_DISTANCE, CELL);
        int maxZ = Math.floorDiv(player.getBlockZ() + APPEAR_DISTANCE, CELL);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                Cell cell = new Cell(level, x, z, cave);
                Camp camp = camps.get(cell);
                if (camp != null && (camp.center != null || now < camp.lookupAt)) continue;
                if (!isLoaded(cell)) continue;
                camp = new Camp();
                camp.center = findPlace(cell);
                camp.lookupAt = now + LOOKUP_AGAIN_TICKS;
                camps.put(cell, camp);
                return true;
            }
        }
        return false;
    }

    private int countMobs() {
        int count = 0;
        for (Camp camp : camps.values()) {
            count += camp.helpers.size();
            for (Slot slot : camp.slots) if (slot.mob != null && !slot.mob.isRemoved()) count++;
        }
        return count;
    }

    /** @return false if the camp can be forgotten */
    private boolean update(Cell cell, Camp camp, List<ServerPlayer> players, int now) {
        if (camp.center == null) return now < camp.lookupAt;
        double nearest = Double.MAX_VALUE;
        for (ServerPlayer player : players) {
            if (Math.abs(player.getY() - camp.center.getY()) > MAX_HEIGHT_DIFFERENCE) continue;
            double dx = player.getX() - camp.center.getX();
            double dz = player.getZ() - camp.center.getZ();
            nearest = Math.min(nearest, Math.sqrt(dx * dx + dz * dz));
        }

        if (camp.leaderCheck != null) camp.leaderCheck.run();
        camp.helpers.removeIf(helper -> !helper.isAlive() || helper.isRemoved());
        if (nearest > KEEP_DISTANCE) dismissHelpers(camp);

        boolean fighting = false;
        for (Slot slot : camp.slots) {
            if (slot.mob == null) continue;
            if (slot.mob.isAlive() && !slot.mob.isRemoved()) {
                // They would vanish one by one otherwise, while players are still in sight
                if (nearest <= KEEP_DISTANCE) slot.mob.setNoActionTime(0);
                fighting |= slot.mob.getTarget() != null;
                continue;
            }
            if (slot.mob.getHealth() <= 0) camp.returnAt = now + RETURN_TICKS;
            slot.mob = null;
        }

        if (now < camp.returnAt) return true;
        // The cell of a camp reaches further than that. Forgetting it at once would have it looked up again every second
        // for as long as somebody stays in its cell but away from the camp.
        if (nearest > KEEP_DISTANCE && camp.isEmpty()) return now < camp.lookupAt;
        if (fighting || nearest > APPEAR_DISTANCE || nearest < MIN_PLAYER_DISTANCE) return true;
        if (full || !camp.slots.isEmpty() && camp.slots.stream().allMatch(slot -> slot.mob != null)) return true;
        if (!isLoaded(cell) || !cell.level().isPositionEntityTicking(camp.center) || !isAllowed(cell.level(), camp.center)) return true;
        if (camp.isEmpty()) {
            // Someone may have built there in the meantime
            if (cell.cave() ? !hasCaveRoom(cell.level(), camp.center) : !hasRoom(cell.level(), camp.center.getX(), camp.center.getZ())) return false;
            camp.slots = chooseMobs(cell, camp.center);
            camp.helper = camp.slots.stream().map(slot -> slot.data).filter(EncounterSpawnPlacement::isRanged).findFirst().orElse(null);
            giveCharacter(cell, camp);
        }
        for (Slot slot : camp.slots) {
            if (slot.mob != null) continue;
            slot.mob = spawn(cell, camp.center, slot.data);
            if (slot.mob == null) continue;
            camp.squad.add(slot.mob);
            if (slot.trait != null) promote(cell, camp, slot);
            else if (slot.data.leadsCamp() && camp.squad.tactician().leader() == null) camp.squad.tactician().setLeader(slot.mob);
            if (slot.trait == null && slot.mob.getMobLevel() >= TEAMWORK_LEVEL && slot.mob.usesTactics()) strengthen(slot.mob, Attribute.MAX_HEALTH, TEAMWORK_HEALTH);
        }
        if (camp.wantsTechnique && !camp.squad.members().isEmpty()) {
            camp.wantsTechnique = false;
            camp.squad.tactician().setTechnique(Technique.random(camp.squad.tactician().style(), camp.squad.tactician().leader() != null, random));
        }
        full = maxMobs > 0 && countMobs() >= maxMobs;
        // Without waiting, a camp that has no monsters or no room for all of them would try again every second
        if (camp.slots.isEmpty() || camp.slots.stream().anyMatch(slot -> slot.mob == null)) camp.returnAt = now + RETURN_TICKS;
        return true;
    }

    private boolean isAllowed(ServerLevel level, BlockPos center) {
        Location location = toLocation(level, center);
        Region region = factions.getRegionManager().getRegionByLocation(location);
        if (region != null && (region.getMode() == RegionMode.SAFE_ZONE || region.getMode() == RegionMode.PVP)) return false;
        // The land of a town is for building. Only what the town itself has to deal with appears there.
        if (region != null && region.isOwned()) {
            LivingRegions living = factions.getLivingRegions();
            if (living == null || !living.isActive(region)) return false;
        }
        if (DeadLandsGuard.preventsSpawn(location)) return false;
        AABB around = new AABB(center).inflate(EVENT_DISTANCE, 16, EVENT_DISTANCE);
        return level.getEntitiesOfClass(AetherBaseMob.class, around, mob -> mob.isAlive() && mob.getEventRunId() != null).isEmpty();
    }

    // Leaders and special attacks

    private void giveCharacter(Cell cell, Camp camp) {
        camp.leaderCheck = null;
        camp.squad.tactician().setLeader(null);
        camp.squad.tactician().setTechnique(null);
        if (camp.slots.size() < MIN_SIZE - 1) return;
        int campLevel = cell.cave() ? (int) camp.slots.stream().mapToInt(slot -> slot.data.getUsualLevel()).average().orElse(1)
                : averageLevel(factions.getRegionManager().getRegionByLocation(toLocation(cell.level(), camp.center)));
        List<Slot> melee = camp.slots.stream().filter(slot -> !EncounterSpawnPlacement.isRanged(slot.data) && EncounterSpawnPlacement.isHostile(slot.data)).toList();
        boolean hasLeader = !melee.isEmpty() && !hasBornLeader(camp.slots) && campLevel >= LEADER_LEVEL && random.nextDouble() < LEADER_CHANCE;
        if (hasLeader) {
            List<LeaderTrait> traits = new ArrayList<>(List.of(LeaderTrait.values()));
            if (camp.helper == null || campLevel < HELPER_LEVEL) traits.remove(LeaderTrait.CALLS_ARCHERS);
            melee.getFirst().trait = traits.get(random.nextInt(traits.size()));
        }
        camp.wantsTechnique = campLevel >= TECHNIQUE_LEVEL && random.nextDouble() < TECHNIQUE_CHANCE;
    }

    private void promote(Cell cell, Camp camp, Slot slot) {
        AetherBaseMob leader = slot.mob;
        LeaderTrait trait = slot.trait;
        camp.squad.tactician().setLeader(leader);
        // Not so tall that it gets stuck under trees where the others fit through
        double height = leader.getBbHeight();
        leader.setSize(Math.min(LEADER_SIZE, (Math.ceil(height) - 0.01) / height));
        leader.setOwnName(leader.getData().getDisplayName().append(Component.text(" · ")).append(trait.displayName()).color(NamedTextColor.GOLD));
        leader.showNameFromAfar();
        strengthen(leader, Attribute.MAX_HEALTH, LEADER_HEALTH * trait.health());
        strengthen(leader, Attribute.ADVANTAGE_PHYSICAL, trait.damage());
        strengthen(leader, Attribute.ADVANTAGE_MAGICAL, trait.damage());
        strengthen(leader, Attribute.MOVEMENT_SPEED, trait.speed());
        camp.leaderCheck = LeaderTraits.watch(leader, trait == LeaderTrait.FLEES_ONCE, trait == LeaderTrait.CALLS_ARCHERS ? () -> {
            for (int i = 0; i < HELPERS; i++) {
                AetherBaseMob helper = spawn(cell, camp.center, camp.helper);
                if (helper == null) continue;
                camp.helpers.add(helper);
                camp.squad.add(helper);
                if (leader.getTarget() != null) helper.setTarget(leader.getTarget(), EntityTargetEvent.TargetReason.REINFORCEMENT_TARGET);
            }
        } : null);
    }

    private static void strengthen(AetherBaseMob mob, Attribute attribute, double factor) {
        AttributeInstance instance = mob.getBukkitLivingEntity().getAttribute(attribute);
        if (instance == null || factor == 1) return;
        instance.addTransientModifier(new AttributeModifier(CAMP_STRENGTH, factor - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        if (attribute == Attribute.MAX_HEALTH) mob.setHealth(mob.getMaxHealth());
    }

    private static int averageLevel(Region region) {
        if (!(region instanceof PvERegion pve) || pve.getLowerLevelBound() < 0) return 1;
        return (pve.getLowerLevelBound() + pve.getUpperLevelBound()) / 2;
    }

    /** At most half of a camp shoots, as long as there are others to choose from. */
    private List<Slot> balance(List<Slot> slots, Supplier<NPCData> next) {
        for (int attempt = 0; attempt < COMPOSITION_ATTEMPTS; attempt++) {
            List<Slot> archers = slots.stream().filter(slot -> EncounterSpawnPlacement.isRanged(slot.data)).toList();
            if (archers.size() * 2 <= slots.size()) break;
            NPCData other = next.get();
            if (other == null || EncounterSpawnPlacement.isRanged(other) || other.leadsCamp() && hasBornLeader(slots)) continue;
            slots.set(slots.indexOf(archers.getFirst()), new Slot(other));
        }
        return slots;
    }

    // Monsters

    private List<Slot> chooseMobs(Cell cell, BlockPos center) {
        // Regions tell what lives on their surface
        Region region = cell.cave() ? null : factions.getRegionManager().getRegionByLocation(toLocation(cell.level(), center));
        var biome = cell.level().getBiome(center);
        // The same camps every time, so that a place keeps its character
        Random fixed = seeded(cell);
        double chance = region == null ? 1 : config.getRegionSpawnChance(region.getName());
        if (chance == 1) chance = config.getBiomeSpawnChance(biome);
        if (fixed.nextDouble() >= chance) return List.of();

        LivingRegions living = region == null ? null : factions.getLivingRegions();
        // Players look for the enemies that the sidebar names, so others only appear if those have no mobs
        if (living != null && living.isActive(region)) {
            List<Slot> enemies = fill(() -> {
                String id = living.enemy(region);
                return id == null ? null : plugin.getCreatureManager().getByID(id);
            });
            if (!enemies.isEmpty()) return enemies;
        }
        if (region != null && region.isOwned()) return List.of();

        WeightedList<NPCData> pool = region == null ? WeightedList.of() : monsters(config.getSpawnsForRegion(region.getName()));
        if (pool.isEmpty() && config.isUnderground(biome) == cell.cave()) pool = monsters(config.getSpawnsForBiome(biome));
        NPCData first = pool.getRandom(cell.level().getRandom()).orElse(null);
        if (first == null) return List.of();
        if (isLoner(first)) return List.of(new Slot(first));
        WeightedList.Builder<NPCData> friends = WeightedList.builder();
        for (var entry : pool.unwrap()) {
            if (!isLoner(entry.value()) && Objects.equals(first.getFaction(), entry.value().getFaction())) friends.add(entry.value(), entry.weight());
        }
        WeightedList<NPCData> group = friends.build();
        return fill(() -> group.getRandom(cell.level().getRandom()).orElse(null));
    }

    private List<Slot> fill(Supplier<NPCData> next) {
        List<Slot> slots = new ArrayList<>();
        int size = random.nextInt(MIN_SIZE, MAX_SIZE + 1);
        int attempts = COMPOSITION_ATTEMPTS;
        while (size > 0) {
            NPCData data = next.get();
            if (data == null) break;
            // One leader is enough, as long as there are others to choose from
            if (data.leadsCamp() && hasBornLeader(slots) && attempts-- > 0) continue;
            slots.add(new Slot(data));
            size -= data.getDisplayType().getWidth() > LARGE_MOB_WIDTH ? 2 : 1;
        }
        return balance(slots, next);
    }

    private static boolean hasBornLeader(List<Slot> slots) {
        return slots.stream().anyMatch(slot -> slot.data.leadsCamp());
    }

    private WeightedList<NPCData> monsters(WeightedList<String> configured) {
        WeightedList.Builder<NPCData> builder = WeightedList.builder();
        for (var entry : configured.unwrap()) {
            NPCData data = plugin.getCreatureManager().getByID(entry.value());
            if (data != null && data.getMobCategoryOverride() == MobCategory.MONSTER) builder.add(data, entry.weight());
        }
        return builder.build();
    }

    private static boolean isLoner(NPCData data) {
        return data.hasBossBreakbar() || data.isInstancable() || data.isInvulnerable() || AbstractAetherBoss.class.isAssignableFrom(data.getEntityClass());
    }

    private AetherBaseMob spawn(Cell cell, BlockPos center, NPCData data) {
        ServerLevel level = cell.level();
        AetherBaseMob mob = null;
        try {
            mob = create(level, data, cell.cave() ? -1 : level(factions.getRegionManager().getRegionByLocation(toLocation(level, center))));
            for (int attempt = 0; attempt < 12 && !mob.isRemoved(); attempt++) {
                int x = center.getX() + random.nextInt(-CAMP_RADIUS, CAMP_RADIUS + 1);
                int z = center.getZ() + random.nextInt(-CAMP_RADIUS, CAMP_RADIUS + 1);
                int y = cell.cave() ? caveFloor(level, x, center.getY(), z) : top(level, x, z);
                if (Math.abs(y + 1 - center.getY()) > MAX_STEP || !cell.cave() && ground(level.getBlockState(new BlockPos(x, y, z))) != Ground.NATURAL) continue;
                mob.snapTo(x + 0.5, y + 1, z + 0.5, random.nextFloat() * 360, 0);
                if (!EncounterSpawnPlacement.fits(level, mob)) continue;
                mob.applyRelativeHome();
                if (!mob.hasHome()) mob.setHomeTo(center, HOME_RADIUS);
                // Mobs with a model only show it this way.
                mob.addToWorld();
                if (!mob.getBukkitEntity().isValid()) break;
                return mob;
            }
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().warning("Could not spawn " + data.getID() + " in a camp: " + e.getMessage());
        }
        if (mob != null && !mob.isRemoved()) mob.discard();
        return null;
    }

    private static AetherBaseMob create(ServerLevel level, NPCData data, int mobLevel) throws ReflectiveOperationException {
        Class<? extends AetherBaseMob> type = data.getEntityClass();
        org.bukkit.World world = level.getWorld();
        AetherBaseMob mob = mobLevel == -1
                ? type.getConstructor(NPCData.class, org.bukkit.World.class).newInstance(data, world)
                : type.getConstructor(NPCData.class, org.bukkit.World.class, Integer.class).newInstance(data, world, mobLevel);
        mob.spawnReason = CreatureSpawnEvent.SpawnReason.NATURAL;
        return mob;
    }

    private int level(Region region) {
        if (!(region instanceof PvERegion pve)) return -1;
        int lower = pve.getLowerLevelBound();
        int upper = pve.getUpperLevelBound();
        return lower == -1 || upper == -1 || upper <= lower ? -1 : random.nextInt(lower, upper + 1);
    }

    // Places

    private static Random seeded(Cell cell) {
        return new Random(cell.x() * 341873128712L + cell.z() * 132897987541L + (cell.cave() ? CAVE_SEED : 0));
    }

    private static boolean isLoaded(Cell cell) {
        int x = cell.x() * CELL;
        int z = cell.z() * CELL;
        int reach = BUILDING_DISTANCE - CELL_MARGIN;
        return cell.level().hasChunksAt(x - reach, z - reach, x + CELL + reach, z + CELL + reach);
    }

    private BlockPos findPlace(Cell cell) {
        Random fixed = seeded(cell);
        for (int attempt = 0; attempt < PLACE_ATTEMPTS; attempt++) {
            int x = cell.x() * CELL + fixed.nextInt(CELL_MARGIN, CELL - CELL_MARGIN);
            int z = cell.z() * CELL + fixed.nextInt(CELL_MARGIN, CELL - CELL_MARGIN);
            if (cell.cave()) {
                BlockPos cave = findCave(cell.level(), x, z);
                if (cave != null) return cave;
                continue;
            }
            if (hasRoom(cell.level(), x, z)) return new BlockPos(x, top(cell.level(), x, z) + 1, z);
        }
        return null;
    }

    /** Whether the ground is mostly even and dry, a few trees aside, without buildings close by. */
    private static boolean hasRoom(ServerLevel level, int x, int z) {
        int height = top(level, x, z);
        if (ground(level.getBlockState(new BlockPos(x, height, z))) != Ground.NATURAL) return false;
        int total = 0;
        int bad = 0;
        for (int dx = -GROUND_RADIUS; dx <= GROUND_RADIUS; dx++) {
            for (int dz = -GROUND_RADIUS; dz <= GROUND_RADIUS; dz++) {
                if (dx * dx + dz * dz > GROUND_RADIUS * GROUND_RADIUS) continue;
                int y = top(level, x + dx, z + dz);
                total++;
                if (ground(level.getBlockState(new BlockPos(x + dx, y, z + dz))) != Ground.NATURAL || Math.abs(y - height) > MAX_STEP) bad++;
            }
        }
        if (bad * 5 > total) return false;
        // A single odd block is a rock or a fallen log rather than a house
        int built = 0;
        for (int radius = GROUND_RADIUS + 3; radius <= BUILDING_DISTANCE; radius += 4) {
            for (int direction = 0; direction < 16; direction++) {
                double angle = Math.PI * direction / 8;
                int px = x + (int) Math.round(Math.cos(angle) * radius);
                int pz = z + (int) Math.round(Math.sin(angle) * radius);
                if (ground(level.getBlockState(new BlockPos(px, top(level, px, pz), pz))) == Ground.BUILT && ++built > 4) return false;
            }
        }
        return true;
    }

    /** The highest cave of a biome that lies underground, if there is room for a camp in it. */
    private BlockPos findCave(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos feet = new BlockPos.MutableBlockPos();
        for (int y = top(level, x, z) - CAVE_DEPTH; y > level.getMinY(); y--) {
            if (!isCaveFloor(level, x, y - 1, z)) continue;
            feet.set(x, y, z);
            if (config.isUnderground(level.getBiome(feet))) return hasCaveRoom(level, feet) ? feet.immutable() : null;
        }
        return null;
    }

    /** Whether most of the ground around it is about as high, and nobody has built there. */
    private static boolean hasCaveRoom(ServerLevel level, BlockPos feet) {
        if (!isCaveFloor(level, feet.getX(), feet.getY() - 1, feet.getZ())) return false;
        int total = 0;
        int bad = 0;
        for (int dx = -GROUND_RADIUS; dx <= GROUND_RADIUS; dx++) {
            for (int dz = -GROUND_RADIUS; dz <= GROUND_RADIUS; dz++) {
                if (dx * dx + dz * dz > GROUND_RADIUS * GROUND_RADIUS) continue;
                total++;
                if (caveFloor(level, feet.getX() + dx, feet.getY(), feet.getZ() + dz) == Integer.MIN_VALUE) bad++;
            }
        }
        return bad * 3 <= total;
    }

    /** @return the ground in that column that is closest to a height, or {@link Integer#MIN_VALUE} if there is none */
    private static int caveFloor(ServerLevel level, int x, int feet, int z) {
        for (int step = 0; step <= MAX_STEP; step++) {
            if (isCaveFloor(level, x, feet - 1 - step, z)) return feet - 1 - step;
            if (isCaveFloor(level, x, feet - 1 + step, z)) return feet - 1 + step;
        }
        return Integer.MIN_VALUE;
    }

    /** Whether one can stand on that block, with some room above. */
    private static boolean isCaveFloor(ServerLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, y, z);
        BlockState floor = level.getBlockState(pos);
        if (!floor.isCollisionShapeFullBlock(level, pos) || !isCaveGround(floor)) return false;
        for (int up = 1; up <= CAVE_HEIGHT; up++) {
            pos.setY(y + up);
            BlockState above = level.getBlockState(pos);
            if (!above.getFluidState().isEmpty() || !above.getCollisionShape(level, pos).isEmpty()) return false;
        }
        return true;
    }

    /** Caves are made of other blocks than the land above. */
    private static boolean isCaveGround(BlockState block) {
        return ground(block) == Ground.NATURAL || block.is(Blocks.DRIPSTONE_BLOCK) || block.is(Blocks.MUSHROOM_STEM) || block.is(Blocks.BROWN_MUSHROOM_BLOCK)
                || block.is(Blocks.RED_MUSHROOM_BLOCK) || block.is(Blocks.VERDANT_FROGLIGHT) || block.is(Blocks.OCHRE_FROGLIGHT) || block.is(Blocks.PEARLESCENT_FROGLIGHT);
    }

    private static int top(ServerLevel level, int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
    }

    private static Ground ground(BlockState block) {
        if (!block.getFluidState().isEmpty() || block.is(BlockTags.ICE)) return Ground.WATER;
        if (block.is(BlockTags.LOGS) || block.is(BlockTags.LEAVES)) return Ground.PLANT;
        if (block.is(BlockTags.SUBSTRATE_OVERWORLD) || block.is(BlockTags.SAND) || block.is(BlockTags.BASE_STONE_OVERWORLD) || block.is(BlockTags.TERRACOTTA)
                || block.is(BlockTags.SNOW) || block.is(Blocks.GRAVEL) || block.is(Blocks.DIRT_PATH) || block.is(Blocks.CLAY)
                || block.is(Blocks.CALCITE) || block.is(Blocks.SANDSTONE) || block.is(Blocks.RED_SANDSTONE) || block.is(Blocks.COBBLESTONE)
                || block.is(Blocks.MOSSY_COBBLESTONE) || block.is(Blocks.BASALT) || block.is(Blocks.BLACKSTONE)
                || block.is(Blocks.SOUL_SAND) || block.is(Blocks.SOUL_SOIL)) {
            return Ground.NATURAL;
        }
        return Ground.BUILT;
    }

    private static Location toLocation(ServerLevel level, BlockPos pos) {
        return new Location(level.getWorld(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }
}
