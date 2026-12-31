package de.erethon.aether.creature.hellhound;

import de.erethon.aether.creature.ModelledMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.papyrus.CraftPDamageType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftSound;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

/**
 * A hound of ash with a belly of fire. It hunts in a pack like any other beast, but bites, leaps, howls and breathes fire
 * with the animations of its model. What it can do depends on the modelId, see {@link HellhoundKind}.
 */
public class Hellhound extends ModelledMob {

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
    private final HellhoundGoal moves;
    private boolean running;
    private int fastTicks;
    private int bitAt = -BITE_TICKS;

    protected Hellhound(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        kind = HellhoundKind.GAUNT;
        moves = new HellhoundGoal(this);
    }

    public Hellhound(NPCData data, World world) {
        this(data, world, null);
    }

    public Hellhound(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
        kind = HellhoundKind.of(data.getCfg().getString("modelId"));
        moves = new HellhoundGoal(this);
        // Fire is where it comes from. It still walks around lava, because it would sink.
        setPathfindingMalus(PathType.FIRE, 0);
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 0);
        goalSelector.addGoal(-1, moves);
    }

    HellhoundKind kind() {
        return kind;
    }

    boolean isHowling() {
        return moves.isHowling();
    }

    /** How large its model is, which all distances grow with. */
    double size() {
        return getModel().getScaleModifier();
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
        double away = Math.hypot(target.getX() - getX(), target.getZ() - getZ());
        return away <= kind.reach() * size() + target.getBbWidth() / 2 && Math.abs(target.getY() - getY()) <= BITE_HEIGHT * size();
    }

    /** Whoever it bites can also hit its head. */
    @Override
    protected BoundingBox meleeBounds() {
        Vector head = getBukkitEntity().getLocation().toVector().add(facing().multiply(kind.mouth() * size()));
        return super.meleeBounds().union(head).union(head.setY(getY() + 1));
    }

    Vector facing() {
        double yaw = Math.toRadians(getYRot());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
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

    /** It has its own ways to leap and to call. */
    @Override
    public boolean hasOwnTechniques() {
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        boolean hurt = super.hurtServer(level, source, amount, type);
        if (hurt && amount > 0 && isAlive()) moves.onHurt();
        return hurt;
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
    public @Nullable SoundEvent getAmbientSound() {
        return sound(data.getAmbientSound(), super.getAmbientSound());
    }

    @Override
    public @Nullable SoundEvent getHurtSound(DamageSource source) {
        return sound(data.getHurtSound(), super.getHurtSound(source));
    }

    @Override
    public @Nullable SoundEvent getDeathSound() {
        return sound(data.getDeathSound(), super.getDeathSound());
    }

    private static @Nullable SoundEvent sound(@Nullable Sound chosen, @Nullable SoundEvent usual) {
        return chosen == null ? usual : CraftSound.bukkitToMinecraft(chosen);
    }

    void play(String animation, int fade) {
        running = false;
        getModel().getAnimationComponent().playAnimation(animation, false, fade);
    }
}
