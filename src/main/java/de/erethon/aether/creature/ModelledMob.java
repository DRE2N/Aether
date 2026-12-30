package de.erethon.aether.creature;

import com.magmaguy.freeminecraftmodels.animation.AnimationStateType;
import com.magmaguy.freeminecraftmodels.customentity.ModeledEntity;
import com.magmaguy.freeminecraftmodels.utils.DataMappings;
import de.erethon.aether.Aether;
import de.erethon.hecate.Hecate;
import de.erethon.hecate.ui.EntityStatusDisplay;
import de.erethon.papyrus.CraftPDamageType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

public class ModelledMob extends AetherBaseMob {

    private static final NamespacedKey MARKER_KEY = new NamespacedKey("erethon", "no_nametag");

    private ModeledEntity model;

    private EntityStatusDisplay display;
    private double hitboxHeight;

    public ModelledMob(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public ModelledMob(NPCData data, World world) {
        this(data, world, null);
    }

    public ModelledMob(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
        displayType = net.minecraft.world.entity.EntityTypes.PIG; // Hardcode this for now
        String id = data.cfg.getString("modelId");
        if (id == null) {
            Aether.addException("ModelledMob " + data.getID(), "Missing  modelId", "Add a modelId or remove the ModelledMob base class", null);
            prepare();
            return;
        }
        entityData = DataMappings.getSynchedEntityData(displayType);
        this.model = new ModeledEntity(id, getBukkitEntity().getLocation());
        model.setScaleModifier(data.cfg.getDouble("modelScale", 1));
        if (model == null) {
            Aether.addException("ModelledMob " + data.getID(), "Could not find model with id " + id, "Make sure the model is loaded correctly", null);
            valid = false;
            return;
        }
        hitboxHeight = model.getSkeletonBlueprint().getHitbox().getHeight() * model.getScaleModifier();
        getBukkitEntity().setVisibleByDefault(false);
        getBukkitEntity().getPersistentDataContainer().set(MARKER_KEY, PersistentDataType.BOOLEAN, true);
        prepare();
    }

    /** Its attributes, equipment and actions need the entity data of the invisible body, which only exists later. */
    @Override
    protected boolean preparesItself() {
        return true;
    }

    @Override
    public void setSize(double factor) {
        super.setSize(factor);
        model.setScaleModifier(model.getScaleModifier() * factor);
        hitboxHeight *= factor;
    }

    @Override
    public void addToWorld() {
        if (isRemoved()) return; // Its spawn conditions are not met
        super.addToWorld();
        model.spawn(getBukkitEntity());
        model.setUnderlyingEntity(getBukkitEntity());
        if (!hasNameplate()) return;
        Hecate hecate = Hecate.getInstance();
        display = new EntityStatusDisplay(getBukkitLivingEntity());
        display.useModelAnchor(hitboxHeight, () -> {
            var viewers = model.getViewers();
            viewers.removeIf(id -> {
                var viewer = org.bukkit.Bukkit.getPlayer(id);
                return viewer == null || !de.erethon.aether.qxl.QxlInstanceScope.canInteract(this, (org.bukkit.entity.Entity) viewer);
            });
            return viewers;
        });
        hecate.getStatusDisplayManager().addStatusDisplay(getBukkitLivingEntity(), display);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        boolean hurt = super.hurtServer(level, source, amount, type);
        if (hurt) model.getSkeleton().tint();
        return hurt;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        playAttackAnimation();
        return super.doHurtTarget(level, target);
    }

    public void playAttackAnimation() {
        if (model.hasAnimation("attack")) {
            model.playAnimation("attack", false, false);
        }
    }

    /** Whether its name, health and effects float above it. */
    protected boolean hasNameplate() {
        return true;
    }

    public ModeledEntity getModel() {
        return model;
    }

    /** Gives it another body in the same tick. The old one is gone at once. */
    protected void swapModel(String id) {
        ModeledEntity old = model;
        ModeledEntity next = new ModeledEntity(id, getBukkitEntity().getLocation());
        next.setScaleModifier(old.getScaleModifier());
        next.spawn(getBukkitEntity());
        next.getSkeleton().getSkeletonWatchers().refresh();
        model = next;
        old.removeModel();
    }

    /**
     * Takes parts off its body, together with everything that hangs on them. A new body from {@link #swapModel} is
     * complete again.
     *
     * @param bones gets the names from Blockbench
     */
    public void hideBones(Predicate<String> bones) {
        model.hideBones(bones);
    }

    public void showBones(Predicate<String> bones) {
        model.showBones(bones);
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (model.hasAnimation("death")) {
            model.removeWithDeathAnimation();
        } else {
            model.removeWithMinimizedAnimation();
        }
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        super.onRemoval(reason);
        if (model == null) return;
        // The body is gone after a second, but the model still has to finish dying.
        model.setTickedByOwner(false);
        if (reason == RemovalReason.KILLED && model.isDying()) return;
        model.setMarkForRemoval(true);
    }

    private void syncSkeletonWithEntity() {
        if (isDeadOrDying()) return;
        model.getSkeleton().setCurrentHeadPitch(getXRot());
        model.getSkeleton().setCurrentHeadYaw(getYHeadRot());
    }

    @Override
    protected void onFirstSpawn() {
        super.onFirstSpawn();
        setInvisible(true);
    }

    @Override
    public void tick() {
        super.tick();
        syncSkeletonWithEntity();
        if (model.isTickedByOwner()) model.tick();
        boolean isMoving = getDeltaMovement().horizontalDistanceSqr() > 0.0001 && !isDeadOrDying();
        AnimationStateType targetState = isMoving ? AnimationStateType.WALK : AnimationStateType.IDLE;

        // Whatever else it is doing, it finishes that first.
        if (!isDeadOrDying() && !model.getAnimationComponent().isBusy()) {
            AnimationStateType shown = model.getAnimationComponent().getAnimationManager() == null ? targetState : model.getAnimationComponent().getAnimationManager().getCurrentType();
            if (shown != targetState && model.hasAnimation(targetState.name().toLowerCase())) model.playAnimation(targetState.name().toLowerCase(), false, true);
        }
        if (display != null) display.moveModelAnchor();
    }
}
