package de.erethon.aether.creature.boss;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Finds the place at which the Leshy comes back out of the ground: close to his target, and behind a trunk if there is one. */
final class Cover {

    /** What stands between a place and the target. */
    enum Screen {
        NONE(0), WALL(12), TRUNK(24);

        /** So many blocks further away it may be than a place without it. */
        private final double worth;

        Screen(double worth) {
            this.worth = worth;
        }
    }

    static final double NEAREST = 8;
    static final double FARTHEST = 18;
    /** Closer to where he was, nobody would notice that he has moved. */
    static final double MOVES = 5;
    private static final double RING_GAP = 2.5;
    private static final int DIRECTIONS = 24;
    /** So many of the best places are asked whether he can dash from there. */
    private static final int ASKED = 24;
    /** How much higher or lower than the target it may be. */
    private static final double CLIMB = 2;
    /** How uneven the ground below his feet may be. */
    private static final double UNEVEN = 1;
    /** Height at which a trunk has to hide him. */
    private static final double BREAST = 1.6;

    /** So far to the side he steps out of his cover, in blocks. */
    private static final double[] SIDESTEPS = {1.75, 2.5, 3.25};
    /** How finely the way of a dash is checked, along the ground and up and down. */
    private static final double STRIDE = 0.5;
    private static final double RISE = 0.1;
    /** The target may move away while he dashes. */
    private static final double SPARE = 1;

    private record Spot(Location place, double rank) {
    }

    /** @param step how high he can step up without jumping */
    record Body(double width, double height, double step) {
    }

    /**
     * An attack that runs straight ahead and then strikes.
     *
     * @param length how far he runs, in blocks
     * @param reach  of the blow at its end
     */
    record Dash(double length, double reach) {

        /** From further away the blow would only just touch the target, or miss it on uneven ground. */
        double farthest() {
            return length + reach - SPARE;
        }
    }

    /** What the search has to know about the world. */
    interface Land {

        /** See {@link Cover#ground(Location, double, double, double)}. */
        @Nullable Location ground(Location place, double level, double climb, double width);

        boolean hasRoom(Location ground, double width, double height);

        Screen screen(Location target, Location place);
    }

    private static final Land WORLD = new Land() {
        @Override
        public @Nullable Location ground(Location place, double level, double climb, double width) {
            return Cover.ground(place, level, climb, width);
        }

        @Override
        public boolean hasRoom(Location ground, double width, double height) {
            return Cover.hasRoom(ground, width, height);
        }

        @Override
        public Screen screen(Location target, Location place) {
            return Cover.screen(target, place);
        }
    };

    private Cover() {
    }

    /**
     * How good a place is, higher is better. Of two places behind the same kind of cover the one closer to him wins.
     *
     * @param toTarget distance between the place and the target
     * @param toBoss   distance between the place and where he is now
     * @param toHome   distance between the place and the middle of his arena
     * @return negative infinity if he must not go there
     */
    static double rank(double toTarget, double toBoss, double toHome, double leash, @NotNull Screen screen) {
        if (toTarget < NEAREST || toTarget > FARTHEST || toBoss < MOVES || toHome > leash) return Double.NEGATIVE_INFINITY;
        return screen.worth - toBoss;
    }

    /**
     * @param from where he is
     * @param body all of it needs room
     * @param dash should be possible from there or from right beside it. Only without such a place the best cover counts.
     * @return a place on the ground that looks at the target, or null if there is none
     */
    static @Nullable Location find(@NotNull Location from, @NotNull Location target, @NotNull Location home, double leash, @NotNull Body body, @NotNull Dash dash) {
        World world = target.getWorld();
        if (world != from.getWorld() || world != home.getWorld()) return null;
        return find(WORLD, from, target, home, leash, body, dash);
    }

    static @Nullable Location find(@NotNull Land land, @NotNull Location from, @NotNull Location target, @NotNull Location home, double leash,
                                   @NotNull Body body, @NotNull Dash dash) {
        // Whoever jumps is above the ground that counts.
        Location below = land.ground(target, target.getY(), CLIMB, 0);
        Location place = search(land, from, target, home, below == null ? target.getY() : below.getY(), leash, body, dash);
        // Whoever stands on a rock or a roof must not keep him from vanishing. Then the ground of his clearing counts.
        return place != null ? place : search(land, from, target, home, home.getY(), leash, body, dash);
    }

    /** @param level height of the ground that he looks for */
    private static @Nullable Location search(Land land, Location from, Location target, Location home, double level, double leash, Body body, Dash dash) {
        double turn = ThreadLocalRandom.current().nextDouble(2 * Math.PI);
        List<Spot> spots = new ArrayList<>();
        for (double away = NEAREST; away <= FARTHEST; away += RING_GAP) {
            for (int i = 0; i < DIRECTIONS; i++) {
                double angle = turn + i * 2 * Math.PI / DIRECTIONS;
                // A little inside of the rings, so that rounding does not throw out the first and the last one.
                double far = Math.clamp(away, NEAREST + 0.01, FARTHEST - 0.01);
                Location place = target.clone().add(Math.cos(angle) * far, 0, Math.sin(angle) * far);
                double toBoss = flat(place, from), toHome = flat(place, home);
                if (rank(far, toBoss, toHome, leash, Screen.NONE) == Double.NEGATIVE_INFINITY) continue;
                Location ground = land.ground(place, level, CLIMB, body.width());
                if (ground != null) spots.add(new Spot(ground, rank(far, toBoss, toHome, leash, land.screen(target, ground))));
            }
        }
        // The room for his body takes the longest to check, so only the best ones are asked.
        spots.sort(Comparator.comparingDouble(Spot::rank).reversed());
        Location best = null;
        int asked = 0;
        for (Spot spot : spots) {
            boolean near = flat(spot.place, target) <= dash.farthest();
            if ((best != null && !near) || !land.hasRoom(spot.place, body.width(), body.height())) continue;
            if (best == null) best = spot.place;
            if (!near) continue;
            if (dashStart(land, spot.place, from, target, home, leash, body, dash) != null) return lookAt(spot.place, target);
            if (++asked == ASKED) break;
        }
        return best == null ? null : lookAt(best, target);
    }

    private static Location lookAt(Location place, Location target) {
        return place.setDirection(target.toVector().subtract(place.toVector()).setY(0));
    }

    /**
     * From where he can dash at his target. A trunk that hides him would also stop him.
     *
     * @param cover where he wants to come out of the ground
     * @param from  where he has been before
     * @return the cover if nothing is in the way, otherwise a place right beside it, or null if there is none
     */
    static @Nullable Location dashStart(@NotNull Location cover, @NotNull Location from, @NotNull Location target, @NotNull Location home, double leash,
                                        @NotNull Body body, @NotNull Dash dash) {
        return dashStart(WORLD, cover, from, target, home, leash, body, dash);
    }

    static @Nullable Location dashStart(@NotNull Land land, @NotNull Location cover, @NotNull Location from, @NotNull Location target, @NotNull Location home, double leash,
                                        @NotNull Body body, @NotNull Dash dash) {
        if (isLaneFree(land, cover, target, body, dash)) return cover;
        double away = flat(cover, target);
        if (away < STRIDE) return null;
        double sideX = -(target.getZ() - cover.getZ()) / away, sideZ = (target.getX() - cover.getX()) / away;
        int first = ThreadLocalRandom.current().nextBoolean() ? 1 : -1;
        for (double step : SIDESTEPS) {
            for (int side = first; side != -3 * first; side -= 2 * first) {
                Location place = cover.clone().add(sideX * step * side, 0, sideZ * step * side);
                double toTarget = flat(place, target);
                if (toTarget > dash.farthest() || rank(toTarget, flat(place, from), flat(place, home), leash, Screen.NONE) == Double.NEGATIVE_INFINITY) continue;
                Location ground = land.ground(place, cover.getY(), CLIMB, body.width());
                if (ground == null || !land.hasRoom(ground, body.width(), body.height()) || !isLaneFree(land, ground, target, body, dash)) continue;
                return lookAt(ground, target);
            }
        }
        return null;
    }

    /** Whether all of his body gets close enough to the target for the blow at the end of the dash. */
    static boolean isLaneFree(@NotNull Location start, @NotNull Location target, @NotNull Body body, @NotNull Dash dash) {
        return isLaneFree(WORLD, start, target, body, dash);
    }

    static boolean isLaneFree(@NotNull Land land, @NotNull Location start, @NotNull Location target, @NotNull Body body, @NotNull Dash dash) {
        double away = flat(start, target);
        if (away > dash.farthest()) return false;
        // Behind that the blow reaches the target anyway.
        double length = Math.min(dash.length(), away - dash.reach() + SPARE);
        if (length <= 0) return true;
        Vector way = target.toVector().subtract(start.toVector()).setY(0).normalize();
        double y = start.getY();
        for (int i = 1; i <= Math.ceil(length / STRIDE); i++) {
            Location place = start.clone().add(way.clone().multiply(Math.min(length, i * STRIDE)));
            double risen = 0;
            while (!isFree(land, place, y + risen, body)) {
                risen += RISE;
                if (risen > body.step() + 1e-6) return false;
            }
            y += risen;
            // Downhill he is on the ground again before the next step up.
            for (double sunk = 0; risen == 0 && sunk < STRIDE - 1e-6 && isFree(land, place, y - RISE, body); sunk += RISE) y -= RISE;
        }
        return true;
    }

    private static boolean isFree(Land land, Location place, double y, Body body) {
        place.setY(y);
        return land.hasRoom(place, body.width(), body.height());
    }

    private static double flat(Location one, Location other) {
        return Math.hypot(one.getX() - other.getX(), one.getZ() - other.getZ());
    }

    private static Screen screen(Location target, Location place) {
        Vector eyes = target.toVector().add(new Vector(0, BREAST, 0));
        Vector way = place.toVector().add(new Vector(0, BREAST, 0)).subtract(eyes);
        RayTraceResult hit = target.getWorld().rayTraceBlocks(eyes.toLocation(target.getWorld()), way, way.length(), FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlock() == null) return Screen.NONE;
        return Tag.LOGS.isTagged(hit.getHitBlock().getType()) ? Screen.TRUNK : Screen.WALL;
    }

    /**
     * The solid ground at a place. Water and the tops of trees do not count.
     *
     * @param level how high it should be
     * @param climb how far it may be above or below that
     * @param width of whoever stands there. All corners need ground, and nothing of it is above their feet.
     * @return null if there is none
     */
    static @Nullable Location ground(@NotNull Location place, double level, double climb, double width) {
        double highest = Double.NEGATIVE_INFINITY, lowest = Double.POSITIVE_INFINITY;
        int corners = width > 0 ? 5 : 1;
        for (int i = 0; i < corners; i++) {
            double x = i == 0 ? 0 : (i % 2 == 0 ? 0.5 : -0.5) * width, z = i == 0 ? 0 : (i < 3 ? 0.5 : -0.5) * width;
            Location above = new Location(place.getWorld(), place.getX() + x, level + climb + 0.01, place.getZ() + z);
            RayTraceResult hit = place.getWorld().rayTraceBlocks(above, new Vector(0, -1, 0), 2 * climb + 0.02, FluidCollisionMode.NEVER, true);
            if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() != BlockFace.UP) return null;
            Block block = hit.getHitBlock();
            if (Tag.LEAVES.isTagged(block.getType()) || block.getRelative(BlockFace.UP).isLiquid()) return null;
            double y = hit.getHitPosition().getY();
            highest = Math.max(highest, y);
            lowest = Math.min(lowest, y);
        }
        if (highest - lowest > UNEVEN) return null;
        return new Location(place.getWorld(), place.getX(), highest, place.getZ());
    }

    static boolean hasRoom(@NotNull Location ground, double width, double height) {
        double half = width / 2;
        return !ground.getWorld().hasCollisionsIn(new BoundingBox(ground.getX() - half, ground.getY() + 0.05, ground.getZ() - half,
                ground.getX() + half, ground.getY() + height, ground.getZ() + half));
    }
}
