package de.erethon.aether.creature.boss;

import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/** Blows that hang in the air, marked on the ground, until all of them strike at the same moment. */
public final class Echoes {

    private static final double REACH_UP = 3;

    private record Echo(Telegraph telegraph, Location from, Vector direction, Strike strike) {

        private boolean hits(Player player) {
            if (player.getWorld() != from.getWorld()) return false;
            Vector way = player.getLocation().toVector().subtract(from.toVector());
            double aside = way.getX() * direction.getZ() - way.getZ() * direction.getX();
            return Math.abs(way.getY()) <= REACH_UP && strike.hits(way.dot(direction), aside);
        }
    }

    private final List<Echo> echoes = new ArrayList<>();

    /**
     * @param ticks until they are going to strike, for the clock on the mark
     */
    public void lane(LivingEntity caster, Location from, Vector direction, double length, double width, TelegraphStyle style, int ticks) {
        Vector way = direction.clone().setY(0).normalize();
        Telegraph telegraph = Telegraph.lane(from, way, length, width).by(caster).style(style).timer().charge(ticks).show();
        echoes.add(new Echo(telegraph, from.clone(), way, Strike.line(0, length, width, 0)));
    }

    public void circle(LivingEntity caster, Location center, double radius, TelegraphStyle style, int ticks) {
        Telegraph telegraph = Telegraph.circle(center, radius).by(caster).style(style).timer().charge(ticks).show();
        echoes.add(new Echo(telegraph, center.clone(), new Vector(0, 0, 1), Strike.circle(0, radius, 0, 0)));
    }

    /** All of them strike now. Whoever stands in several is hit once. */
    public void strike(Collection<Player> players, Consumer<Player> hit) {
        for (Player player : players) if (echoes.stream().anyMatch(echo -> echo.hits(player))) hit.accept(player);
        echoes.clear();
    }

    /** They fade without hurting anybody. */
    public void clear() {
        echoes.forEach(echo -> echo.telegraph().close());
        echoes.clear();
    }
}
