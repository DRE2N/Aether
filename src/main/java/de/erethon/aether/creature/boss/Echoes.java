package de.erethon.aether.creature.boss;

import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

/**
 * Blows that hang in the air, marked on the ground. Once they are released, they strike one after another in the order
 * in which they were made, and each mark fills until its turn.
 */
public final class Echoes {

    private static final double REACH_UP = 3;

    /** @param from middle of the short side at which it begins */
    public record Lane(Location from, Vector direction, double length, double width) {

        /** A lane with this place in its middle. */
        static Lane through(Location middle, Vector direction, double length, double width) {
            Vector way = direction.clone().setY(0).normalize();
            return new Lane(middle.clone().subtract(way.clone().multiply(length / 2)), way, length, width);
        }

        Location end() {
            return from.clone().add(direction.clone().multiply(length));
        }

        /** Lights up as something passes along it. */
        void flash(LivingEntity caster, TelegraphStyle style) {
            mark(caster, style).strike(8).show();
        }

        private Telegraph mark(LivingEntity caster, TelegraphStyle style) {
            return Telegraph.lane(from, direction, length, width).by(caster).style(style);
        }

        private boolean hits(Player player) {
            if (player.getWorld() != from.getWorld()) return false;
            Vector way = player.getLocation().toVector().subtract(from.toVector());
            double aside = way.getX() * direction.getZ() - way.getZ() * direction.getX();
            return Math.abs(way.getY()) <= REACH_UP && Strike.line(0, length, width, 0).hits(way.dot(direction), aside);
        }
    }

    private static final class Echo {

        private final LivingEntity caster;
        private final TelegraphStyle style;
        private final List<Lane> lanes;
        private List<Telegraph> marks;
        /** Ticks until it strikes, or -1 as long as it waits. */
        private int left = -1;

        private Echo(LivingEntity caster, TelegraphStyle style, List<Lane> lanes) {
            this.caster = caster;
            this.style = style;
            this.lanes = lanes;
            marks = lanes.stream().map(lane -> lane.mark(caster, style).lasting(-1).show()).toList();
        }

        private void release(int ticks) {
            left = ticks;
            close();
            marks = lanes.stream().map(lane -> lane.mark(caster, style).timer().charge(ticks).show()).toList();
        }

        private void close() {
            marks.forEach(Telegraph::close);
        }
    }

    private final List<Echo> echoes = new ArrayList<>();

    /** One blow, which can run along several lanes at once. */
    public void add(LivingEntity caster, TelegraphStyle style, List<Lane> lanes) {
        echoes.add(new Echo(caster, style, lanes));
    }

    /** A blow that does not wait for the others. */
    public void strikeIn(LivingEntity caster, TelegraphStyle style, List<Lane> lanes, int ticks) {
        Echo echo = new Echo(caster, style, lanes);
        echo.release(ticks);
        echoes.add(echo);
    }

    /** @return ticks until the last one strikes */
    public int release(int first, int gap) {
        int ticks = first;
        for (Echo echo : echoes) {
            echo.release(ticks);
            ticks += gap;
        }
        return echoes.isEmpty() ? 0 : ticks - gap;
    }

    /**
     * To be called every tick.
     *
     * @param landed gets the lanes of a blow when it strikes
     */
    public void tick(Collection<Player> players, Consumer<Player> hit, Consumer<List<Lane>> landed) {
        for (Iterator<Echo> all = echoes.iterator(); all.hasNext(); ) {
            Echo echo = all.next();
            if (echo.left < 0 || --echo.left > 0) continue;
            all.remove();
            landed.accept(echo.lanes);
            for (Player player : players) if (echo.lanes.stream().anyMatch(lane -> lane.hits(player))) hit.accept(player);
        }
    }

    public boolean isEmpty() {
        return echoes.isEmpty();
    }

    /** They fade without hurting anybody. */
    public void clear() {
        echoes.forEach(Echo::close);
        echoes.clear();
    }
}
