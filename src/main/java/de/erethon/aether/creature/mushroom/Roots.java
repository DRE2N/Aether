package de.erethon.aether.creature.mushroom;

import de.erethon.spellbook.api.EffectData;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Roots that break out of the ground and hold whoever stands there. Rolling away, or a heavy blow against their mushroom, frees them. */
final class Roots extends Props {

    static final double RADIUS = 1.2;
    /** Whoever gets that far away is free. */
    private static final double HOLDS_UNTIL = 1.9;
    private static final NamespacedKey HELD = new NamespacedKey("aether", "mushroom_roots");
    private static final Map<Attribute, Double> HOLD = Map.of(Attribute.MOVEMENT_SPEED, -0.95, Attribute.JUMP_STRENGTH, -1.0);
    private static final String SLOW = "Slow";
    private static final Set<UUID> EVERYBODY_HELD = new HashSet<>();

    private final Set<LivingEntity> held = new HashSet<>();
    private final int ticks;

    private Roots(CaveMushroom owner, Location place, int ticks) {
        super(owner, "cave_mushroom_roots", place, "rise");
        this.ticks = ticks;
    }

    static @NotNull Roots grow(@NotNull CaveMushroom owner, @NotNull Vec3 ground, int ticks) {
        Location place = owner.location(ground);
        place.setYaw(owner.getRandom().nextInt(360));
        place.getWorld().playSound(place, Sound.BLOCK_ROOTED_DIRT_BREAK, SoundCategory.HOSTILE, 1.6f, 0.5f);
        place.getWorld().playSound(place, Sound.ENTITY_EVOKER_FANGS_ATTACK, SoundCategory.HOSTILE, 0.8f, 0.7f);
        place.getWorld().spawnParticle(Particle.BLOCK, place.clone().add(0, 0.2, 0), 30, 0.5, 0.1, 0.5, Material.ROOTED_DIRT.createBlockData());
        return new Roots(owner, place, ticks);
    }

    static boolean isHeld(@NotNull LivingEntity entity) {
        return EVERYBODY_HELD.contains(entity.getUUID());
    }

    void hold(@NotNull LivingEntity victim) {
        if (!EVERYBODY_HELD.add(victim.getUUID())) return;
        held.add(victim);
        var entity = (org.bukkit.entity.LivingEntity) victim.getBukkitEntity();
        HOLD.forEach((attribute, amount) -> {
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance == null) return;
            instance.removeModifier(HELD);
            instance.addTransientModifier(new AttributeModifier(HELD, amount, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        });
        // They see on their screen that something slows them down.
        EffectData slow = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(SLOW);
        if (slow != null) entity.addEffect(owner.getBukkitLivingEntity(), slow, ticks, 1);
    }

    private void release(LivingEntity victim) {
        EVERYBODY_HELD.remove(victim.getUUID());
        var entity = (org.bukkit.entity.LivingEntity) victim.getBukkitEntity();
        for (Attribute attribute : HOLD.keySet()) {
            AttributeInstance instance = entity.getAttribute(attribute);
            if (instance != null) instance.removeModifier(HELD);
        }
    }

    @Override
    boolean live() {
        held.removeIf(victim -> {
            Vec3 away = victim.position().subtract(place.getX(), place.getY(), place.getZ());
            if (victim.isAlive() && !victim.isRemoved() && victim.level() == owner.level() && away.length() <= HOLDS_UNTIL) return false;
            release(victim);
            return true;
        });
        return age < ticks;
    }

    void sink() {
        end(true);
    }

    @Override
    void onEnd() {
        held.forEach(this::release);
        held.clear();
        place.getWorld().playSound(place, Sound.BLOCK_ROOTS_BREAK, SoundCategory.HOSTILE, 1, 0.7f);
    }
}
