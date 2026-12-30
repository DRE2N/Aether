package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.kyori.adventure.key.Key;
import net.minecraft.world.damagesource.DamageSource;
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

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static de.erethon.aether.creature.boss.StrixPorcelainMoves.*;

/**
 * The figurine of Strix, a lady on a bell. She keeps away and throws shards in three lanes. Whoever gets hold of her has
 * peace from those, but her bell spins, and now and then she glides away.
 */
public class StrixFigurine extends StrixPorcelainGuardian {

    private static final Key THROW = Key.key("item.trident.throw");
    private static final Key BELL = Key.key("block.bell.use");
    private static final Key GLIDE = Key.key("block.amethyst_block.step");

    /** The outer lanes appear together with the one in the middle, which belongs to the move itself. */
    private static final int LANES_FROM = 2;
    private static final double SHARD_PUSH = 0.7;
    /** Degrees between two lanes. */
    private static final double SPREAD = 24;
    private static final int SHARDS_PER_LANE = 3;
    private static final int SHARD_TICKS = 5;
    private static final double REACH_UP = 3;

    private static final double GLIDES = 9;
    private static final int GLIDE_TICKS = 70;
    private static final int GLIDE_REST = 300;
    /** From the middle of the hall. */
    private static final double GLIDES_WITHIN = 16;

    private static final EntityDimensions BODY = EntityDimensions.scalable(WIDEST, 4.2f);

    private final Map<Integer, Telegraph> lanes = new HashMap<>();
    private int glidesIn = GLIDE_REST / 2;

    protected StrixFigurine(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public StrixFigurine(NPCData data, World world) {
        this(data, world, null);
    }

    public StrixFigurine(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, FIGURINE);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return BODY;
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        super.onFight(fighters);
        if (!isAttacking() || isBreakbarBroken()) closeLanes();
        if (glidesIn > 0) glidesIn--;
        if (!awake() || !isFree() || glidesIn > 0 || fighters.stream().noneMatch(player -> distance(player) < HELD)) return;
        glidesIn = GLIDE_REST;
        glideAway(fighters);
    }

    private void glideAway(List<Player> fighters) {
        Location here = getBukkitEntity().getLocation();
        IntStream.range(0, 12).mapToObj(i -> here.clone().add(new Vector(GLIDES, 0, 0).rotateAroundY(i * Math.PI / 6)))
                .filter(place -> away(place, middle()) <= GLIDES_WITHIN)
                .max(Comparator.comparingDouble(place -> fighters.stream().mapToDouble(player -> away(place, player.getLocation())).min().orElse(0)))
                .ifPresent(place -> {
                    sound(GLIDE, 2, 0.6f);
                    goTo(place, GLIDE_TICKS);
                });
    }

    private static double away(Location one, Location other) {
        return Math.hypot(one.getX() - other.getX(), one.getZ() - other.getZ());
    }

    // -- Shards

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        super.onMove(move, frame);
        // A piece may have broken off in the middle of a throw.
        if (frame == 0) closeLanes();
        if (move.animation().equals("spin")) {
            if (frame == 4) sound(BELL, 2, 0.5f);
            return;
        }
        if (!move.animation().equals("fan")) return;
        if (frame == LANES_FROM) {
            for (int side : new int[]{-1, 1}) {
                lanes.put(side, Telegraph.lane(getBukkitEntity().getLocation(), way(side), LANE * size(), LANE_WIDTH * size())
                        .by(getBukkitLivingEntity()).onlyFor(this::showsMarksTo).style(TelegraphStyle.STEEL).charge(THROWS_AT - frame).show());
            }
        } else if (frame > LANES_FROM && frame <= THROW_AIMS) {
            lanes.forEach((side, lane) -> {
                lane.face(way(side));
                lane.move(getBukkitEntity().getLocation().add(way(side).multiply(LANE * size() / 2)));
            });
        }
        if (frame == THROWS_AT) throwShards();
    }

    private Vector way(int side) {
        return facing().rotateAroundY(Math.toRadians(SPREAD * side));
    }

    private void throwShards() {
        // They burst by themselves.
        lanes.clear();
        sound(THROW, 2, 0.8f);
        sound(CLINK, 1.6f, 1.3f);
        for (int side = -1; side <= 1; side++) {
            Location hand = getBukkitEntity().getLocation().add(0, 2 * size(), 0).add(way(side).multiply(0.8 * size()));
            Location end = getBukkitEntity().getLocation().add(0, 0.6, 0).add(way(side).multiply(LANE * size()));
            StrixPorcelainShards.volley(hand, end, SHARDS_PER_LANE, SHARD_TICKS);
        }
        // The move itself hits whoever stands in the middle, and nobody is hit twice.
        for (Player player : opponents()) {
            if (isInLane(player, 0) || !isInLane(player, -1) && !isInLane(player, 1)) continue;
            hurt(player, SHARD_DAMAGE, SHARD_PUSH);
        }
    }

    private boolean isInLane(Player player, int side) {
        if (Math.abs(player.getY() - getY()) > REACH_UP) return false;
        Vector way = way(side), to = player.getLocation().toVector().subtract(getBukkitEntity().getLocation().toVector()).setY(0).multiply(1 / size());
        return Strike.line(0, LANE, LANE_WIDTH, 0).hits(to.dot(way), to.getX() * way.getZ() - to.getZ() * way.getX());
    }

    private void closeLanes() {
        lanes.values().forEach(Telegraph::close);
        lanes.clear();
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (isDeadOrDying()) closeLanes();
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        super.onRemoval(reason);
        closeLanes();
    }
}
