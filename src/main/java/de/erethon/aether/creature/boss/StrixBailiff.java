package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import net.kyori.adventure.key.Key;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;

import static de.erethon.aether.creature.boss.StrixPorcelainMoves.*;

/**
 * The bailiff of Strix, a heavy figure with huge fists. He walks up to the players, runs down whoever keeps away, and
 * whoever steps to his side gets the back of his hand.
 */
public class StrixBailiff extends StrixPorcelainGuardian {

    private static final Key IMPACT = Key.key("item.mace.smash_ground");
    private static final Key STEPS = Key.key("entity.iron_golem.step");
    private static final Key SCRAPE = Key.key("block.grindstone.use");

    /** Whoever stands farther to the side than that has left the reach of his fists. */
    private static final double BESIDE = 60;

    private static final EntityDimensions BODY = EntityDimensions.scalable(WIDEST, 4.1f);

    protected StrixBailiff(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public StrixBailiff(NPCData data, World world) {
        this(data, world, null);
    }

    public StrixBailiff(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, BAILIFF);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return BODY;
    }

    @Override
    protected @Nullable String nextMove(double distance) {
        if (!isRested("backhand")) return null;
        Player beside = opponents().stream().filter(this::isBeside).min(Comparator.comparingDouble(this::distance)).orElse(null);
        if (beside == null) return null;
        chase(beside);
        return "backhand";
    }

    private boolean isBeside(Player player) {
        if (distance(player) > HAND) return false;
        Vector way = player.getLocation().toVector().subtract(getBukkitEntity().getLocation().toVector()).setY(0);
        return way.lengthSquared() > 0.01 && Math.toDegrees(way.angle(facing())) > BESIDE;
    }

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        super.onMove(move, frame);
        if (!move.animation().equals("charge")) return;
        if (frame == 6) sound(SCRAPE, 2, 0.6f);
        if (frame >= CHARGE_FROM && frame < CHARGE_UNTIL && frame % 4 == 0) sound(STEPS, 2, 0.6f);
        if (frame == CHARGE_UNTIL) halt();
    }

    @Override
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
        if (!move.animation().equals("fist")) return;
        sound(IMPACT, 2, 0.8f);
        sound(CLINK, 1.2f, 0.6f);
        StrixPorcelainShards.dust(getBukkitLivingEntity(), impact.clone().add(0, 0.3, 0), 30, 1.2);
    }
}
