package de.erethon.aether.creature.mushroom;

import de.erethon.spellbook.api.EffectData;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.jetbrains.annotations.NotNull;

/** Red dust above a burst pod. It poisons whoever stands in it. */
final class SporeCloud extends Props {

    static final double RADIUS = 1.5;
    private static final double HEIGHT = 1.8;
    private static final int TICKS = 80;
    private static final int BITES_EVERY = 20;
    private static final int POISON_TICKS = 40;
    private static final String POISON = "Poison";
    private static final Particle.DustOptions RED = new Particle.DustOptions(Color.fromRGB(0xB4584C), 1.3f);
    private static final Particle.DustOptions PALE = new Particle.DustOptions(Color.fromRGB(0xE8D8C4), 1.1f);

    private final Vec3 middle;

    private SporeCloud(CaveMushroom owner, Vec3 middle) {
        super(owner, "cave_mushroom_cloud", owner.location(middle), "rise");
        this.middle = middle;
    }

    static void spread(@NotNull CaveMushroom owner, @NotNull Vec3 ground) {
        new SporeCloud(owner, ground);
    }

    @Override
    boolean live() {
        if (age % 3 == 0) dust(place.clone().add(0, 0.6, 0), 3, RADIUS / 2, 0.35);
        if (age % BITES_EVERY == BITES_EVERY / 2) {
            for (LivingEntity victim : owner.enemies(middle, RADIUS, HEIGHT)) poison(owner, victim, POISON_TICKS);
        }
        return age < TICKS;
    }

    static void poison(@NotNull CaveMushroom owner, @NotNull LivingEntity victim, int ticks) {
        EffectData poison = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(POISON);
        if (poison != null) ((org.bukkit.entity.LivingEntity) victim.getBukkitEntity()).addEffect(owner.getBukkitLivingEntity(), poison, ticks, 1);
    }

    static void dust(@NotNull Location place, int count, double wide, double high) {
        place.getWorld().spawnParticle(Particle.DUST, place, count, wide, high, wide, 0, RED);
        place.getWorld().spawnParticle(Particle.DUST, place, Math.max(1, count / 2), wide, high, wide, 0, PALE);
    }
}
