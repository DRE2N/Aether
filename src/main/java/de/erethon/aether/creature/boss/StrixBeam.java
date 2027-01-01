package de.erethon.aether.creature.boss;

import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import de.erethon.spellbook.spells.vfx.SkillLook;
import de.erethon.spellbook.spells.vfx.SkillModel;
import de.erethon.spellbook.spells.vfx.SkillVfx;
import net.kyori.adventure.key.Key;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static de.erethon.aether.creature.boss.StrixMoves.*;

/**
 * A ray from her eyes that burns a line into the sand and turns once around her, to one side or the other. Before that
 * she shows where it begins and which way it runs. Close to her somebody can run ahead of it, everybody else has to roll
 * through it: its front edge has the light blue of all blows that are rolled through, and a ring tells each player when.
 */
final class StrixBeam {

    static final double LENGTH = 16;
    static final double WIDTH = 2;
    static final int TURNS = BEAM_UNTIL - BEAM_FROM;
    /** Degrees in a tick. */
    static final double STEP = 360.0 / TURNS;
    /** At the end it lies where it began, and whoever has let it pass there is safe. */
    private static final int BURNS = TURNS - 3;
    private static final double DAMAGE = 0.333;
    private static final double PUSH = 0.3;
    private static final double EDGE = 0.6;
    /** What it burns first is marked together with the place where it begins. */
    private static final double FIRST = 45;
    private static final int FIRST_TICKS = (int) (FIRST / STEP / 2);
    /** She looks at the ground that far in front of her. */
    private static final double LOOKS_AT = 8;
    /** Where her eyes are while she lowers her head, for a model of the normal size. */
    private static final double EYES_UP = 2.54;
    private static final double EYES_AHEAD = 2.3;
    private static final float THICK = 0.35f;
    /** How fast the sparks run that show the way, compared with the ray. */
    private static final double SPARKS = 2;
    /** They run side by side, three blocks from each other. */
    private static final int RUNNERS = 4;
    private static final float RUNNER_SIZE = 1.6f;
    private static final double SEEN_FROM = 48;
    private static final Key BURN = Key.key("entity.blaze.shoot");
    private static final Key HUM = Key.key("block.beacon.ambient");

    private final StrixBoss her;
    /** 1 for clockwise seen from above, and -1 for the other way. */
    private final int side;
    private final int marked;
    private final Set<Player> struck = new HashSet<>();
    private final Map<Player, DodgeCue> cues = new HashMap<>();
    private Location here;
    private float start;
    private @Nullable Telegraph begins;
    private @Nullable Telegraph first;
    private @Nullable Telegraph line;
    private @Nullable Telegraph edge;
    private @Nullable BlockDisplay ray;
    private final List<ItemDisplay> runners = new ArrayList<>();

    /** @param ahead how many ticks before a blow its mark appears right now */
    StrixBeam(@NotNull StrixBoss her, int side, int ahead) {
        this.her = her;
        this.side = side;
        marked = Math.max(BEAM_AIMS, BEAM_FROM - ahead);
    }

    /** To be called in every frame of her move. */
    void tick(int frame, @NotNull List<Player> players) {
        if (frame < marked) return;
        if (frame == marked) {
            here = her.getBukkitEntity().getLocation();
            start = here.getYaw();
            announce();
        }
        if (frame < BEAM_FROM) {
            sparks(frame);
            players.forEach(player -> cue(player, frame));
            return;
        }
        if (frame >= BEAM_UNTIL) {
            close();
            return;
        }
        int turned = frame - BEAM_FROM;
        float yaw = yaw(turned);
        her.face(yaw);
        Vector way = way(yaw), lead = way((float) (yaw + 90 * side));
        if (frame == BEAM_FROM) light(way, lead);
        point(yaw, way, lead);
        burn(players, turned, way);
        players.forEach(player -> cue(player, frame));
    }

    private float yaw(int turned) {
        return (float) (start + side * STEP * turned);
    }

    private static Vector way(float yaw) {
        return new Vector(-Math.sin(Math.toRadians(yaw)), 0, Math.cos(Math.toRadians(yaw)));
    }

    private void announce() {
        begins = Telegraph.lane(here, way(start), LENGTH, WIDTH).by(her.getBukkitLivingEntity()).style(TelegraphStyle.STEEL).charge(BEAM_FROM - marked).show();
        first = Telegraph.cone(here, LENGTH, FIRST, way((float) (start + side * FIRST / 2))).by(her.getBukkitLivingEntity()).style(TelegraphStyle.STEEL)
                .charge(BEAM_FROM - marked + FIRST_TICKS).show();
    }

    /** They run from where it begins to where it goes. */
    private void sparks(int frame) {
        double along = (frame - marked) * STEP * SPARKS;
        PlainParticles.show(her.getBukkitLivingEntity(), here, SEEN_FROM, viewer -> {
            Particle.DustOptions light = new Particle.DustOptions(DodgeCue.LIGHT, 1.8f);
            for (int i = 1; i <= RUNNERS; i++) {
                for (double behind = 0; behind < STEP * SPARKS; behind += STEP / 2) viewer.spawnParticle(Particle.DUST, spark(along + behind, i), 1, 0, 0, 0, 0, light, true);
            }
        });
        Quaternionf turn = SkillVfx.projectileRotation(way((float) (start + side * (along + 90))));
        for (int i = 1; i <= RUNNERS; i++) {
            Location place = spark(along, i);
            if (runners.size() < i) runners.add(SkillModel.spawn(SkillLook.painted(her.getBukkitLivingEntity()), place, "sharpshooter", "bolt", new Vector3f(RUNNER_SIZE), turn));
            else {
                SkillVfx.move(runners.get(i - 1), place);
                SkillModel.pose(runners.get(i - 1), new Vector3f(), new Vector3f(RUNNER_SIZE), turn, 1);
            }
        }
    }

    private Location spark(double along, int number) {
        return here.clone().add(way((float) (start + side * along)).multiply(3 * number)).add(0, 0.3, 0);
    }

    private void stopSparks() {
        runners.forEach(ItemDisplay::remove);
        runners.clear();
    }

    private void light(Vector way, Vector lead) {
        stopSparks();
        line = Telegraph.lane(here, way, LENGTH, WIDTH).by(her.getBukkitLivingEntity()).style(TelegraphStyle.PYRE).lasting(TURNS).show();
        edge = Telegraph.lane(here.clone().add(lead.clone().multiply((WIDTH + EDGE) / 2)), way, LENGTH, EDGE).by(her.getBukkitLivingEntity()).aura()
                .style(TelegraphStyle.SCOPE).color(DodgeCue.LIGHT).lasting(TURNS).show();
        double up = EYES_UP * her.size(), ahead = EYES_AHEAD * her.size();
        Vector down = new Vector(0, 0.1 - up, LOOKS_AT - ahead);
        Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), down.toVector3f().normalize());
        Vector3f from = turn.transform(new Vector3f(-THICK / 2, -THICK / 2, 0)).add(0, (float) up, (float) ahead);
        Location place = here.clone();
        place.setPitch(0);
        ray = here.getWorld().spawn(place, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(Material.SHROOMLIGHT.createBlockData());
            display.setBrightness(new Display.Brightness(15, 15));
            display.setViewRange(2);
            display.setTeleportDuration(1);
            display.setTransformation(new Transformation(from, turn, new Vector3f(THICK, THICK, (float) down.length()), new Quaternionf()));
        });
        her.play(BURN, 1.6f, 0.5f);
        her.play(HUM, 1.6f, 1.8f);
    }

    private void point(float yaw, Vector way, Vector lead) {
        Location middle = here.clone().add(way.clone().multiply(LENGTH / 2));
        line.face(way);
        line.move(middle);
        edge.face(way);
        edge.move(middle.clone().add(lead.clone().multiply((WIDTH + EDGE) / 2)));
        Location place = here.clone();
        place.setYaw(yaw);
        place.setPitch(0);
        ray.teleport(place);
        // All others see the lane burn.
        PlainParticles.show(her.getBukkitLivingEntity(), here, SEEN_FROM, viewer -> {
            for (double along = 2; along < LENGTH; along += 2) {
                viewer.spawnParticle(Particle.FLAME, here.clone().add(way.clone().multiply(along)).add(0, 0.15, 0), 2, 0.3, 0.05, 0.3, 0.01, null, true);
            }
            viewer.spawnParticle(Particle.LAVA, here.clone().add(way.clone().multiply(LOOKS_AT)).add(0, 0.2, 0), 1);
        });
    }

    /** Whoever rolls is not hit, and can still be hit if they stay inside for longer than that. */
    private void burn(List<Player> players, int turned, Vector way) {
        if (turned > BURNS) return;
        for (Player player : players) {
            if (!struck.contains(player) && Blasts.Area.lane(here, way, LENGTH, WIDTH).hits(player) && her.hurt(player, DAMAGE, PUSH)) struck.add(player);
        }
    }

    // -- When to roll

    /** The ring closes with the ray, and opens again for somebody who runs ahead of it. */
    private void cue(Player player, int frame) {
        int left = arrives(player, frame);
        DodgeCue cue = cues.get(player);
        if (left <= 0 || left > DodgeCue.TICKS) {
            if (cue != null) cue.close();
            cues.remove(player);
        } else if (cue == null) cues.put(player, new DodgeCue(her.getBukkitLivingEntity(), player, left, BEAM_UNTIL - frame));
        else cue.retime(left);
    }

    /** @return ticks until it reaches them if they stand still, or 0 if it does not come any more */
    private int arrives(Player player, int frame) {
        if (struck.contains(player)) return 0;
        Location place = player.getLocation();
        int turned = frame - BEAM_FROM;
        return arrives(place.getX() - here.getX(), place.getZ() - here.getZ(), start, side, turned);
    }

    /**
     * @param x      where somebody stands, seen from her
     * @param turned ticks since it has begun to turn, negative before that
     * @return ticks until its front edge reaches that place, or 0 if it is there, has passed or does not reach that far
     */
    static int arrives(double x, double z, double start, int side, int turned) {
        double away = Math.hypot(x, z);
        if (away > LENGTH || away < WIDTH / 2) return 0;
        double angle = side * (Math.toDegrees(Math.atan2(-x, z)) - start);
        double wide = Math.toDegrees(Math.asin(Math.min(1, WIDTH / 2 / away)));
        double edge = ((angle - wide) % 360 + 360) % 360;
        // It already begins on top of them.
        if (edge > 360 - 2 * wide) edge = 0;
        int left = (int) Math.ceil(edge / STEP) - turned;
        return edge / STEP > BURNS ? 0 : Math.max(0, left);
    }

    /** @return ticks until this player has to roll, or 0 if nothing comes towards them */
    int left(@NotNull Player player) {
        DodgeCue cue = cues.get(player);
        return cue == null ? 0 : cue.left();
    }

    void close() {
        stopSparks();
        for (Telegraph mark : new Telegraph[]{begins, first, line, edge}) if (mark != null) mark.close();
        if (ray != null) ray.remove();
        ray = null;
        cues.values().forEach(DodgeCue::close);
        cues.clear();
    }
}
