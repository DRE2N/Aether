package de.erethon.aether.tools;

import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.event.entity.CreatureSpawnEvent;

public class NMSUtils {

    public static ArmorStand spawnInvisibleArmorstand(Location location, boolean invisible, boolean marker, boolean invulnerable, String name) {
        CraftWorld craftWorld = (CraftWorld) location.getWorld();
        Level world = craftWorld.getHandle();
        ArmorStand stand = new ArmorStand(net.minecraft.world.entity.EntityTypes.ARMOR_STAND, world);
        stand.setInvisible(invisible);
        stand.collides = false;
        stand.setMarker(marker);
        stand.getBukkitEntity().setInvulnerable(invulnerable);
        stand.getBukkitEntity().teleport(location);
        stand.getBukkitEntity().setCustomName(name);
        stand.setCustomNameVisible(true);
        world.addFreshEntity(stand, CreatureSpawnEvent.SpawnReason.CUSTOM);
        return stand;
    }

    public static Entity spawnEntityWithoutSending(Location location, EntityType type) {
        CraftWorld craftWorld = (CraftWorld) location.getWorld();
        ServerLevel world = craftWorld.getHandle();
        return type.create(world, EntitySpawnReason.NATURAL);
    }

    /*public static void setDisplayType(org.bukkit.entity.Entity entity, NPCData data) {
        EntityType type = data.getDisplayType();
        if (type == null) {
            return;
        }
        CraftEntity craftEntity = (CraftEntity) entity;
        craftEntity.getHandle().displayEntityType = type;

    }

    public static EntityType getDisplayType(org.bukkit.entity.Entity entity) {
        CraftEntity craftEntity = (CraftEntity) entity;
        EntityType type = craftEntity.getHandle().displayEntityType;
        if (type == null) {
            return EntityType.PIG;
        }
        return type;
    }*/

    public static void addEntity(Entity entity, Location location) {
        entity.getBukkitEntity().teleport(location);
        Level world = entity.level();
        world.addFreshEntity(entity, CreatureSpawnEvent.SpawnReason.CUSTOM);
    }

    /** Uses what the tracker sent last, not the live state, because the next movement packets only contain the difference to it. */
    public static ClientboundAddEntityPacket getAddEntityPacketWithType(Entity entity, ServerEntity tracker, EntityType<?> type) {
        Vec3 base = tracker.getPositionBase();
        return new ClientboundAddEntityPacket(entity.getId(), entity.getUUID(), base.x(), base.y(), base.z(), tracker.getLastSentXRot(), tracker.getLastSentYRot(), type, 0, tracker.getLastSentMovement(), tracker.getLastSentYHeadRot());
    }

}
