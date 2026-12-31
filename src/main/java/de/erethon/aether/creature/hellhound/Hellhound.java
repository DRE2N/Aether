package de.erethon.aether.creature.hellhound;

import de.erethon.aether.creature.NPCData;
import de.erethon.aether.creature.moves.MovesetMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

/**
 * A hound of ash with a belly of fire. It hunts in a pack like any other beast, but bites, leaps, howls and breathes fire
 * with the animations of its model. What it can do depends on the modelId, see {@link HellhoundKind}.
 */
public class Hellhound extends MovesetMob {

    /** Length of the animation in which it rises from the ashes. */
    private static final int RISE_TICKS = 46;
    /** Blocks per tick from which on it runs instead of walking. */
    private static final double RUNS_FROM = 0.15;
    /** A single step after somebody it has pushed away is not a run. */
    private static final int RUNS_AFTER = 3;
    private static final int BITE_TICKS = 20;
    /** How far above or below it somebody can stand and still be bitten. */
    private static final double BITE_HEIGHT = 2;

    private final HellhoundKind kind;
    private @Nullable HellhoundGoal moves;
    private boolean running;
    private int fastTicks;
    private int bitAt = -BITE_TICKS;

    protected Hellhound(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        kind = HellhoundKind.GAUNT;
    }

    public Hellhound(NPCData data, World world) {
        this(data, world, null);
    }

    public Hellhound(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
        kind = HellhoundKind.of(data.getCfg().getString("modelId"));
        fightWith(moves = new HellhoundGoal(this, kind));
        // Fire is where it comes from. It still walks around lava, because it would sink.
        setPathfindingMalus(PathType.FIRE, 0);
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 0);
    }

    HellhoundKind kind() {
        return kind;
    }

    boolean isHowling() {
        return moves != null && moves.isHowling();
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || tickCount < RISE_TICKS;
    }

    /** Its head is far in front of its body. */
    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        return distanceOnGround(target) <= kind.reach() * size() + target.getBbWidth() / 2 && Math.abs(target.getY() - getY()) <= BITE_HEIGHT * size();
    }

    /** Whoever it bites can also hit its head. */
    @Override
    protected BoundingBox meleeBounds() {
        Vector head = getBukkitEntity().getLocation().toVector().add(facing().multiply(kind.mouth() * size()));
        return super.meleeBounds().union(head).union(head.setY(getY() + 1));
    }

    /** The jaws shut at the end of the windup. */
    @Override
    public void onAttackWindup() {
        bitAt = tickCount;
        play("attack", 2);
    }

    @Override
    public void playAttackAnimation() {
        // Usually it has already begun with the windup.
        if (tickCount - bitAt > BITE_TICKS) onAttackWindup();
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
