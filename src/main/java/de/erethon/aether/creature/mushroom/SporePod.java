package de.erethon.aether.creature.mushroom;

import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** A young mushroom that flies in a high arc and bursts where it lands. What it leaves behind is a {@link SporeCloud}. */
final class SporePod extends Props {

    static final double RADIUS = 1.7;
    private static final double DAMAGE = 0.5;
    private static final double HEIGHT_PER_BLOCK = 0.28;
    private static final double LOWEST_ARC = 0.8;
    private static final double HIGHEST_ARC = 3.5;
    /** So much room it leaves below a ceiling. */
    private static final double CEILING_GAP = 0.7;

    private final Vec3 from;
    private final Vec3 to;
    private final int flight;
    private final double peak;
    private final @Nullable Telegraph area;
    private Vec3 position;

    private SporePod(CaveMushroom owner, Vec3 from, Vec3 to, int flight, @Nullable Telegraph area) {
        Location start = owner.location(from);
        start.setYaw(owner.getYRot());
        super(owner, "cave_mushroom_pod", start, null);
        this.from = from;
        this.to = to;
        this.flight = flight;
        this.area = area;
        position = from;
        peak = peak();
    }

    static void fly(@NotNull CaveMushroom owner, @NotNull Vec3 from, @NotNull Vec3 to, int flight, @Nullable Telegraph area) {
        new SporePod(owner, from, to, flight, area);
    }

    /** Caves can be low. */
    private double peak() {
        double wanted = Math.clamp(from.distanceTo(to) * HEIGHT_PER_BLOCK, LOWEST_ARC, HIGHEST_ARC);
        Vec3 middle = from.lerp(to, 0.5);
        HitResult ceiling = clip(middle, middle.add(0, wanted + CEILING_GAP, 0));
        return ceiling.getType() == HitResult.Type.MISS ? wanted : Math.max(0, ceiling.getLocation().y - middle.y - CEILING_GAP);
    }

    private HitResult clip(Vec3 start, Vec3 end) {
        return owner.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
    }

    @Override
    boolean live() {
        double share = Math.min(1, (double) age / flight);
        Vec3 next = from.lerp(to, share).add(0, MushroomMove.arc(share, peak), 0);
        HitResult hit = share < 1 ? clip(position, next) : null;
        boolean stopped = hit != null && hit.getType() != HitResult.Type.MISS;
        position = stopped ? hit.getLocation() : next;
        Location there = owner.location(position);
        there.setYaw(place.getYaw());
        move(there);
        SporeCloud.dust(there, 2, 0.12, 0.12);
        if (!stopped && share < 1) return true;
        burst();
        return false;
    }

    private void burst() {
        // If it hit a wall, there is nothing left of the danger that was shown.
        boolean arrived = position.distanceTo(to) < 1;
        if (area != null && !arrived) area.close();
        place.getWorld().playSound(place, Sound.ENTITY_SLIME_SQUISH, SoundCategory.HOSTILE, 1.4f, 0.7f);
        place.getWorld().playSound(place, Sound.BLOCK_FUNGUS_BREAK, SoundCategory.HOSTILE, 1.6f, 0.6f);
        SporeCloud.dust(place.clone().add(0, 0.4, 0), 40, 0.6, 0.3);
        Vec3 ground = Props.ground(owner, position);
        if (ground == null) return;
        for (LivingEntity victim : owner.enemies(ground, RADIUS, 1.8)) owner.hurt(victim, DAMAGE, CraftPDamageType.MAGIC, 0);
        SporeCloud.spread(owner, ground);
    }
}
