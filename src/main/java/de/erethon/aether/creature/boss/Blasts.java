package de.erethon.aether.creature.boss;

import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/**
 * Magic of a boss on the ground: areas that fill and then strike, that hang on a player, or that burn for a while. The
 * area warns in the colour that every player has chosen for danger, unless nobody survives it. The light above it is
 * golden.
 */
final class Blasts {

    private static final double REACH_UP = 3;
    /** Light that falls from the sky needs that long to arrive. */
    private static final int LIGHT_AHEAD = 8;
    private static final int LIGHT_TICKS = 14;
    private static final int BURN_GAP = 10;
    private static final int POOL_GAP = 20;

    /**
     * @param reach radius, or length of a lane
     * @param size  radius of the safe middle of a ring, or width of a lane
     */
    record Area(Shape shape, Location place, Vector way, double reach, double size) {

        enum Shape { CIRCLE, RING, LANE }

        static Area circle(Location middle, double radius) {
            return new Area(Shape.CIRCLE, middle.clone(), new Vector(), radius, 0);
        }

        static Area ring(Location middle, double inner, double outer) {
            return new Area(Shape.RING, middle.clone(), new Vector(), outer, inner);
        }

        static Area lane(Location from, Vector way, double length, double width) {
            return new Area(Shape.LANE, from.clone(), way.clone().setY(0).normalize(), length, width);
        }

        /** A lane with this place in its middle. */
        static Area across(Location middle, Vector way, double length, double width) {
            Vector flat = way.clone().setY(0).normalize();
            return lane(middle.clone().subtract(flat.clone().multiply(length / 2)), flat, length, width);
        }

        Area at(Location other) {
            return new Area(shape, other.clone(), way, reach, size);
        }

        boolean hits(Player player) {
            if (player.getWorld() != place.getWorld()) return false;
            Vector away = player.getLocation().toVector().subtract(place.toVector());
            return Math.abs(away.getY()) <= REACH_UP && hits(away.getX(), away.getZ());
        }

        /** Both are seen from its place. Whoever stands in the safe middle of a ring is not hit. */
        boolean hits(double x, double z) {
            return switch (shape) {
                case CIRCLE -> Strike.circle(0, reach, 0, 0).hits(x, z);
                case RING -> Strike.circle(0, reach, 0, 0).hits(x, z) && Math.hypot(x, z) > size;
                case LANE -> Strike.line(0, reach, size, 0).hits(x * way.getX() + z * way.getZ(), x * way.getZ() - z * way.getX());
            };
        }

        private Telegraph mark() {
            return switch (shape) {
                case CIRCLE -> Telegraph.circle(place, reach);
                case RING -> Telegraph.circle(place, reach).inner(size);
                case LANE -> Telegraph.lane(place, way, reach, size);
            };
        }
    }

    private static final class Blast {

        private final LivingEntity caster;
        private final TelegraphStyle style;
        private final TelegraphVolume light;
        private final @Nullable Player carrier;
        private final BiConsumer<Location, List<Player>> landed;
        /** Ticks between two times that it hurts, or 0 if it strikes once at the end. */
        private final int gap;
        private Area area;
        private final Telegraph mark;
        private @Nullable Telegraph shine;
        private int left;

        private Blast(LivingEntity caster, Area area, TelegraphStyle style, TelegraphVolume light, @Nullable Player carrier, int ticks, int gap, BiConsumer<Location, List<Player>> landed) {
            this.caster = caster;
            this.area = area;
            this.style = style;
            this.light = light;
            this.carrier = carrier;
            this.gap = gap;
            this.landed = landed;
            left = ticks;
            Telegraph telegraph = area.mark().by(caster).style(style);
            if (gap > 0) telegraph.volume(light).lasting(ticks);
            else telegraph.timer().charge(ticks);
            if (gap == POOL_GAP) telegraph.aura();
            if (carrier != null) telegraph.follow(carrier);
            mark = telegraph.show();
        }

        /** @return whether it is over */
        private boolean tick(Collection<Player> players) {
            if (carrier != null) {
                // Whoever falls takes the seal along.
                if (!players.contains(carrier)) {
                    close();
                    return true;
                }
                area = area.at(carrier.getLocation());
            }
            left--;
            if (gap > 0) {
                if (left % gap == 0) landed.accept(area.place(), hit(players));
                return left <= 0;
            }
            if (left == LIGHT_AHEAD && light != TelegraphVolume.NONE) shine();
            if (left > 0) return false;
            landed.accept(area.place(), hit(players));
            return true;
        }

        private void shine() {
            shine = area.mark().by(caster).aura().style(style).volume(light).charge(LIGHT_AHEAD).lasting(LIGHT_TICKS);
            if (carrier != null) shine.follow(carrier);
            shine.show();
        }

        private List<Player> hit(Collection<Player> players) {
            return players.stream().filter(area::hits).toList();
        }

        private void close() {
            mark.close();
            if (shine != null) shine.close();
        }
    }

    private final List<Blast> blasts = new ArrayList<>();

    /** @param landed gets everybody inside at the moment it strikes */
    void strike(@NotNull LivingEntity caster, @NotNull Area area, int ticks, @NotNull TelegraphVolume light, @NotNull Consumer<List<Player>> landed) {
        strike(caster, area, TelegraphStyle.PYRE, ticks, light, landed);
    }

    void strike(@NotNull LivingEntity caster, @NotNull Area area, @NotNull TelegraphStyle style, int ticks, @NotNull TelegraphVolume light, @NotNull Consumer<List<Player>> landed) {
        blasts.add(new Blast(caster, area, style, light, null, ticks, 0, (place, hit) -> landed.accept(hit)));
    }

    /** The same for a circle that nobody survives, with a skull on it. */
    void kill(@NotNull LivingEntity caster, @NotNull Location middle, double radius, int ticks, @NotNull TelegraphVolume light, @NotNull Consumer<List<Player>> landed) {
        blasts.add(new Blast(caster, Area.circle(middle, radius), TelegraphStyle.DOOM, light, null, ticks, 0, (place, hit) -> landed.accept(hit)));
    }

    /**
     * Places for circles that never overlap, so that there is always a way out between them: below the players first, then
     * anywhere around the middle until there are enough.
     */
    static @NotNull List<Location> apart(@NotNull List<Location> players, @NotNull Location middle, double reach, double radius, int count, @NotNull RandomGenerator random) {
        List<Location> places = new ArrayList<>();
        for (Location player : players) {
            Location place = player.clone();
            place.setY(middle.getY());
            if (isFree(place, places, 2 * radius)) places.add(place);
        }
        for (int tries = 0; places.size() < count && tries < 200; tries++) {
            Vector way = new Vector(1, 0, 0).rotateAroundY(random.nextDouble(2 * Math.PI));
            Location place = middle.clone().add(way.multiply(reach * Math.sqrt(random.nextDouble())));
            if (isFree(place, places, 2 * radius)) places.add(place);
        }
        return places;
    }

    private static boolean isFree(Location place, List<Location> places, double distance) {
        return places.stream().allMatch(other -> Math.hypot(place.getX() - other.getX(), place.getZ() - other.getZ()) >= distance);
    }

    /** A circle that stays with a player until it strikes. It is gone if they fall before. */
    void carry(@NotNull LivingEntity caster, @NotNull Player carrier, double radius, int ticks, @NotNull TelegraphVolume light, @NotNull BiConsumer<Location, List<Player>> landed) {
        blasts.add(new Blast(caster, Area.circle(carrier.getLocation(), radius), TelegraphStyle.PYRE, light, carrier, ticks, 0, landed));
    }

    /** @param burning gets everybody inside twice a second */
    void burn(@NotNull LivingEntity caster, @NotNull Area area, int ticks, @NotNull Consumer<List<Player>> burning) {
        blasts.add(new Blast(caster, area, TelegraphStyle.PYRE, TelegraphVolume.FLAMES, null, ticks, BURN_GAP, (place, hit) -> burning.accept(hit)));
    }

    /**
     * Something that already lies on the ground, so it has its own colour instead of the one that warns.
     *
     * @param inside gets everybody inside once a second
     */
    void pool(@NotNull LivingEntity caster, @NotNull Area area, @NotNull TelegraphStyle style, int ticks, @NotNull Consumer<List<Player>> inside) {
        blasts.add(new Blast(caster, area, style, TelegraphVolume.NONE, null, ticks, POOL_GAP, (place, hit) -> inside.accept(hit)));
    }

    /** To be called every tick with everybody who takes part. */
    void tick(@NotNull Collection<Player> players) {
        // Whatever lands can make more of them, or end them all.
        for (Blast blast : List.copyOf(blasts)) if (blasts.contains(blast) && blast.tick(players)) blasts.remove(blast);
    }

    boolean isEmpty() {
        return blasts.isEmpty();
    }

    /** They fade without hurting anybody. */
    void clear() {
        blasts.forEach(Blast::close);
        blasts.clear();
    }
}
