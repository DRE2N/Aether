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
    /** Blocks per tick from which on it runs instead of walking. */
    private static final double RUNS_FROM = 0.15;
    /** A single step after somebody it has pushed away is not a run. */
    private static final int RUNS_AFTER = 3;
    /** From its mouth to the farthest place where it bites. */
    private static final double BITE = 0.6;

    private boolean running;
    private int fastTicks;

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

    @Override
    public void tick() {
        double x = getX(), z = getZ();
        super.tick();
        if (isRemoved() || isDeadOrDying()) return;
        boolean fast = Math.hypot(getX() - x, getZ() - z) > RUNS_FROM && onGround();
        fastTicks = fast ? fastTicks + 1 : 0;
        if (running && !fast) {
            running = false;
            getModel().getAnimationComponent().playAnimation("walk", true, 4);
        } else if (!running && fastTicks >= RUNS_AFTER && !getModel().getAnimationComponent().isBusy()) {
            running = getModel().getAnimationComponent().playAnimation("run", true, 4);
        }
    }

    @Override
    public void play(String animation, int fade) {
        running = false;
        super.play(animation, fade);
    }
}
