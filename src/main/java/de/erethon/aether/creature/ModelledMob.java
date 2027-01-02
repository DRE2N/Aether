package de.erethon.aether.creature;

import com.magmaguy.freeminecraftmodels.animation.AnimationStateType;
import com.magmaguy.freeminecraftmodels.customentity.ModeledEntity;
import com.magmaguy.freeminecraftmodels.dataconverter.HitboxBlueprint;
import com.magmaguy.freeminecraftmodels.utils.DataMappings;
import de.erethon.aether.Aether;
import de.erethon.aether.combat.MobSettings;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.hecate.Hecate;
import de.erethon.hecate.ui.EntityStatusDisplay;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.Spellbook;
import de.erethon.spellbook.api.EffectData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.craftbukkit.CraftSound;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

public class ModelledMob extends AetherBaseMob {

    private static final String REACH = "ai.melee.reach", HEIGHT = "ai.melee.height", BLOW_TICKS = "ai.melee.ticks", EFFECTS = "ai.melee.effects";
    public static final MobSettings MELEE = MobSettings.builder().group("Ordinary blows")
            .number(REACH, "Reach (blocks)", 0, 0, 10, 0.1, "From the middle of its body to the farthest place where its weapon or its jaws hit. With 0, it is the reach of the hitbox.")
            .number(HEIGHT, "Height (blocks)", 2, 0.5, 10, 0.1, "How far above or below it somebody can stand and still be hit. Only used together with a reach.")
            .whole(BLOW_TICKS, "Length of the blow (ticks)", 0, 0, 100, "Length of its animation called attack, in which the blow has to land after 10 ticks. With 0, the animation only begins when it hits.")
            .whole(EFFECTS + ".Bleeding", "Bleeding (ticks)", 0, 0, 400, "How long whoever it hits bleeds. Every hit is another wound.")
            .whole(EFFECTS + ".Poison", "Poison (ticks)", 0, 0, 400, "How long whoever it hits is poisoned.")
            .whole(EFFECTS + ".Slow", "Slowness (ticks)", 0, 0, 400, "How long whoever it hits is slowed down.")
            .group("In a camp")
            .toggle(NPCData.LEADER, "Leads its camp", false, "The others follow it, and animals scatter for a moment when it dies. Without such a mob, a camp can get a random leader.")
            .build();

    /** Blocks per tick from which on it runs instead of walking. */
    private static final double RUNS_FROM = 0.15;
    /** A single step after somebody it has pushed away is not a run. */
    private static final int RUNS_AFTER = 3;

    private static final NamespacedKey MARKER_KEY = new NamespacedKey("erethon", "no_nametag");

    private ModeledEntity model;

    private EntityStatusDisplay display;
    private double hitboxHeight;
    private final double reach;
    private final double reachHeight;
    private final int blowTicks;
    private final Map<EffectData, Integer> blowEffects = new HashMap<>();
    private int struckAt = -100;
    private boolean running;
    private int fastTicks;

    public ModelledMob(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        reach = reachHeight = blowTicks = 0;
    }

    public ModelledMob(NPCData data, World world) {
        this(data, world, null);
    }

    public ModelledMob(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
        reach = MELEE.number(data.cfg, REACH);
        reachHeight = MELEE.number(data.cfg, HEIGHT);
        blowTicks = MELEE.whole(data.cfg, BLOW_TICKS);
        ConfigurationSection effects = data.cfg.getConfigurationSection(EFFECTS);
        if (effects != null) for (String id : effects.getKeys(false)) {
            EffectData effect = Spellbook.getEffectData(id);
            if (effect == null) Aether.addException("ModelledMob " + data.getID(), "Unknown effect " + id, "Use the name of an effect of Spellbook in " + EFFECTS, null);
            else if (effects.getInt(id) > 0) blowEffects.put(effect, effects.getInt(id));
        }
        displayType = net.minecraft.world.entity.EntityTypes.PIG; // Hardcode this for now
        String id = data.cfg.getString("modelId");
        if (id == null) {
            Aether.addException("ModelledMob " + data.getID(), "Missing  modelId", "Add a modelId or remove the ModelledMob base class", null);
            prepare();
            return;
        }
        entityData = DataMappings.getSynchedEntityData(displayType);
        ModeledEntity created = new ModeledEntity(id, getBukkitEntity().getLocation());
        // An unknown model has no skeleton at all
        if (created.getSkeletonBlueprint() == null) {
            Aether.addException("ModelledMob " + data.getID(), "Could not find model with id " + id, "Make sure the model is loaded correctly", null);
            prepare();
            return;
        }
        if (created.getSkeletonBlueprint().getHitbox() == null) {
            created.remove();
            Aether.addException("ModelledMob " + data.getID(), "Model " + id + " has no hitbox", "Add a bone called hitbox with one cube to the model", null);
            prepare();
            return;
        }
        this.model = created;
        model.setScaleModifier(data.cfg.getDouble("modelScale", 1));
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
        if (model == null) return; // It will not spawn
        model.setScaleModifier(model.getScaleModifier() * factor);
        hitboxHeight *= factor;
    }

    @Override
    public void addToWorld() {
        if (isRemoved()) return; // Its spawn conditions are not met
        if (model == null) {
            // Its creature has no usable model, which was reported when it was created. Nobody could see it.
            discard();
            return;
        }
        super.addToWorld();
        model.spawn(getBukkitEntity());
        model.setUnderlyingEntity(getBukkitEntity());
        if (!hasNameplate()) return;
        Hecate hecate = Hecate.getInstance();
        display = new EntityStatusDisplay(getBukkitLivingEntity());
        display.useModelAnchor(hitboxHeight, () -> {
            var viewers = model.getViewers();
            QxlInstanceScope.retainInteracting(this, viewers);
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
        float before = vitality(target);
        boolean result = super.doHurtTarget(level, target);
        // The result only tells whether its weapon wore off, which is never the case for claws and teeth
        if (vitality(target) < before && target.getBukkitEntity() instanceof org.bukkit.entity.LivingEntity victim) {
            blowEffects.forEach((effect, ticks) -> victim.addEffect(getBukkitLivingEntity(), effect, ticks, 1));
        }
        return result;
    }

    private static float vitality(Entity entity) {
        return entity instanceof LivingEntity living ? living.getHealth() + living.getAbsorptionAmount() : 0;
    }

    /** From its middle to the farthest place where it hits, or 0 if that is up to its hitbox. */
    protected double reach() {
        return reach * size();
    }

    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        if (reach == 0) return super.isWithinMeleeAttackRange(target);
        return distanceOnGround(target) <= reach() + target.getBbWidth() / 2 && Math.abs(target.getY() - getY()) <= reachHeight * size();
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

    public void play(String animation, int fade) {
        running = false;
        model.getAnimationComponent().playAnimation(animation, false, fade);
    }

    /** It is about to strike, for models whose animation begins before the blow. */
    public void onAttackWindup() {
        if (blowTicks == 0) return;
        struckAt = tickCount;
        play("attack", 2);
    }

    public void playAttackAnimation() {
        if (blowTicks > 0) {
            // Usually it has already begun with the windup.
            if (tickCount - struckAt > blowTicks) onAttackWindup();
            return;
        }
        if (model.hasAnimation("attack")) {
            running = false;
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

    /** @return the hitbox of its model around a body, so that shots and spells hit what players see */
    protected final AABB modelBox(Vec3 place, AABB body) {
        if (model == null) return body; // Asked before the model is there
        HitboxBlueprint hitbox = model.getSkeletonBlueprint().getHitbox();
        double scale = model.getScaleModifier(), half = hitbox.getWidthX() * scale / 2, height = hitbox.getHeight() * scale;
        return body.minmax(new AABB(place.x - half, place.y, place.z - half, place.x + half, place.y + height, place.z + half));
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

    /** Whether it runs by itself when it is fast. Its model needs an animation called run. */
    protected boolean canRun() {
        return model.hasAnimation("run");
    }

    private void runIfFast(double moved) {
        if (isRemoved() || isDeadOrDying() || !canRun()) return;
        boolean fast = moved > RUNS_FROM && onGround();
        fastTicks = fast ? fastTicks + 1 : 0;
        if (running && !fast) {
            running = false;
            model.getAnimationComponent().playAnimation("walk", true, 4);
        } else if (!running && fastTicks >= RUNS_AFTER && !model.getAnimationComponent().isBusy()) {
            running = model.getAnimationComponent().playAnimation("run", true, 4);
        }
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
        double x = getX(), z = getZ();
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
        runIfFast(Math.hypot(getX() - x, getZ() - z));
        if (display != null) display.moveModelAnchor();
    }
}
