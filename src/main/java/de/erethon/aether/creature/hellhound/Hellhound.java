package de.erethon.aether.creature.hellhound;

import de.erethon.aether.creature.ModelledMob;
import de.erethon.aether.creature.NPCData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** A hound of ash with a belly of fire. It rises from the ashes, runs, and does not burn. How it fights is in its file. */
public class Hellhound extends ModelledMob {

    /** Length of the animation in which it rises from the ashes. */
    private static final int RISE_TICKS = 46;
    /** From its mouth to the farthest place where it bites. */
    private static final double BITE = 0.6;

    protected Hellhound(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public Hellhound(NPCData data, World world) {
        this(data, world, null);
    }

    public Hellhound(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
        // Fire is where it comes from. It still walks around lava, because it would sink.
        setPathfindingMalus(PathType.FIRE, 0);
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 0);
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || tickCount < RISE_TICKS;
    }

    /** Its head is far in front of its body, and whoever it bites can also hit it. */
    @Override
    protected BoundingBox meleeBounds() {
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot()).scale(Math.max(0, reach() - BITE * size()));
        Vector head = new Vector(getX() + ahead.x, getY(), getZ() + ahead.z);
        return super.meleeBounds().union(head).union(head.setY(getY() + 1));
    }
}
