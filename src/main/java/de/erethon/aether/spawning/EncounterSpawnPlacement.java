package de.erethon.aether.spawning;

import de.erethon.aether.ai.goals.MeleeAttackGoal;
import de.erethon.aether.ai.goals.RangedBowAttackGoal;
import de.erethon.aether.ai.goals.RangedCrossbowAttackGoal;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.factions.Factions;
import de.erethon.factions.region.Region;
import de.erethon.factions.region.RegionMode;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.AABB;
import org.bukkit.Bukkit;
import org.bukkit.Location;

import java.util.Objects;
import java.util.function.Predicate;

/** Terrain and population checks shared by public natural and authored incidents. */
public final class EncounterSpawnPlacement {

    public static final int MAX_NEARBY_HOSTILES = 4;
    /** Incidents in living regions are meant for groups as well. */
    public static final int MAX_REGIONAL_HOSTILES = 12;
    public static final int BUDGET_RADIUS = 20;
    /** Monsters around a new natural one in a living region, where players come for the incidents. */
    static final int MAX_LIVING_HOSTILES = 8;
    private static final int LIVING_RADIUS = 48;
    private static final int[] EVENT_HEIGHT_OFFSETS = {0, 1, -1, 2, -2, 3, -3};

    private EncounterSpawnPlacement() {
    }

    public static boolean fits(ServerLevel level, AetherBaseMob mob) {
        return fits(level, mob, mob.getBoundingBox());
    }

    private static boolean fits(ServerLevel level, AetherBaseMob mob, AABB bounds) {
        return level.hasChunksAt((int) Math.floor(bounds.minX), (int) Math.floor(bounds.minZ),
                        (int) Math.floor(bounds.maxX), (int) Math.floor(bounds.maxZ))
                && level.getWorldBorder().isWithinBounds(bounds)
                && level.noCollision(mob, bounds) && !level.containsAnyLiquid(bounds);
    }

    public static Location findEventPosition(ServerLevel level, AetherBaseMob mob, Location origin) {
        // Try the authored height first, then nearby footing on uneven terrain.
        for (int dy : EVENT_HEIGHT_OFFSETS) {
            for (int radius = 0; radius <= 3; radius++) {
                for (int x = -radius; x <= radius; x++) {
                    for (int z = -radius; z <= radius; z++) {
                        if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
                        double targetX = origin.getX() + x;
                        double targetY = origin.getY() + dy;
                        double targetZ = origin.getZ() + z;
                        BlockPos feet = BlockPos.containing(targetX, targetY, targetZ);
                        if (!level.isInValidBounds(feet)
                                || !level.hasChunksAt(feet.getX(), feet.getZ(), feet.getX(), feet.getZ())) continue;
                        if (mob.getData().isGravity()) {
                            double floor = level.getBlockFloorHeight(feet);
                            if (!Double.isFinite(floor)) continue;
                            targetY = feet.getY() + floor;
                        }
                        AABB bounds = mob.getBoundingBox().move(targetX - mob.getX(),
                                targetY - mob.getY(), targetZ - mob.getZ());
                        if (fits(level, mob, bounds)) {
                            return new Location(origin.getWorld(), targetX, targetY, targetZ, origin.getYaw(), origin.getPitch());
                        }
                    }
                }
            }
        }
        return null;
    }

    static int publicHostiles(ServerLevel level, BlockPos pos) {
        return publicHostiles(level, new AABB(pos).inflate(BUDGET_RADIUS, 8, BUDGET_RADIUS));
    }

    /** Whether there are enough monsters in a wider area of a living region. */
    static boolean isCrowded(ServerLevel level, BlockPos pos) {
        return publicHostiles(level, new AABB(pos).inflate(LIVING_RADIUS, 24, LIVING_RADIUS)) >= MAX_LIVING_HOSTILES;
    }

    private static int publicHostiles(ServerLevel level, AABB area) {
        return hostiles(level, area, mob -> true);
    }

    private static int hostiles(ServerLevel level, AABB area, Predicate<AetherBaseMob> counts) {
        return level.getEntitiesOfClass(AetherBaseMob.class, area, mob -> mob.isAlive()
                && mob.getInstanceScope() == null && isHostile(mob.getData()) && counts.test(mob)).size();
    }

    public static boolean placeIncidentMob(ServerLevel level, AetherBaseMob mob, Location origin, boolean regional) {
        boolean hostile = isHostile(mob.getData());
        var regionManager = Bukkit.getPluginManager().isPluginEnabled("Factions")
                ? Factions.get().getRegionManager() : null;
        Region region = regionManager == null ? null : regionManager.getRegionByLocation(origin);
        if (hostile && region != null && (region.getMode() == RegionMode.SAFE_ZONE || region.getMode() == RegionMode.PVP)) {
            return false;
        }
        // Monsters that happen to be around must not keep a regional incident from starting.
        AABB around = new AABB(BlockPos.containing(origin.getX(), origin.getY(), origin.getZ())).inflate(BUDGET_RADIUS, 8, BUDGET_RADIUS);
        if (hostile && (regional ? hostiles(level, around, other -> other.getEventRunId() != null) >= MAX_REGIONAL_HOSTILES
                : publicHostiles(level, around) >= MAX_NEARBY_HOSTILES)) {
            return false;
        }

        Predicate<Location> withinSite = location ->
                regionManager == null || Objects.equals(region, regionManager.getRegionByLocation(location));
        // Regional places lie on open ground that nobody prepared, so the height may be a bit off.
        for (int dy : regional ? EVENT_HEIGHT_OFFSETS : new int[]{0}) {
            if (placeAtAuthoredPoint(level, mob, origin.clone().add(0, dy, 0), withinSite)) return true;
        }
        return false;
    }

    public static boolean placeAtAuthoredPoint(ServerLevel level, AetherBaseMob mob, Location origin,
                                                Predicate<Location> withinSite) {
        // Prefer the bound point, then look for nearby footing without changing floors.
        for (int radius = 0; radius <= 3; radius++) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != radius) {
                        continue;
                    }
                    double targetX = origin.getX() + x;
                    double targetZ = origin.getZ() + z;
                    BlockPos pos = BlockPos.containing(targetX, origin.getY(), targetZ);
                    if (!level.isPositionEntityTicking(pos)) {
                        continue;
                    }
                    mob.snapTo(targetX, origin.getY(), targetZ, origin.getYaw(), origin.getPitch());
                    if (fits(level, mob) && level.loadedAndEntityCanStandOn(pos.below(), mob)
                            && withinSite.test(mob.getBukkitEntity().getLocation())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether enemies are taking over the region there right now. */
    public static boolean isLivingRegion(Location location) {
        if (!Bukkit.getPluginManager().isPluginEnabled("Factions")) return false;
        var living = Factions.get().getLivingRegions();
        return living != null && living.isActive(Factions.get().getRegionManager().getRegionByLocation(location));
    }

    public static boolean isHostile(NPCData data) {
        return data.getMobCategoryOverride() == MobCategory.MONSTER && !data.isInvulnerable()
                && ((!data.hasConfiguredGoals() && !data.hasConfiguredTargets())
                || isRanged(data) || data.getGoals().stream().anyMatch(MeleeAttackGoal.class::isInstance));
    }

    static boolean isRanged(NPCData data) {
        return data.getGoals().stream().anyMatch(goal ->
                goal instanceof RangedBowAttackGoal || goal instanceof RangedCrossbowAttackGoal);
    }
}
