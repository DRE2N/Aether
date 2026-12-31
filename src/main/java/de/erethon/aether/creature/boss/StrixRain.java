package de.erethon.aether.creature.boss;

import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Feathers that rain on everybody for a while. A circle follows each player, stands still for a moment, and then the
 * feather lands. Everybody only sees their own circles, but a feather hits whoever stands below it.
 */
final class StrixRain {

    private static final Key LANDS = Key.key("item.trident.hit_ground");
    /** From the first feather to the last one. */
    static final int TICKS = 80;
    static final int GAP = 12;
    /** From the moment in which a circle appears until its feather lands. */
    static final int WARNING = 22;
    static final int STAYS = 10;
    static final double RADIUS = 2.5;
    private static final double DAMAGE = 0.233;
    private static final double HIGH = 13;

    private static final class Feather {
        private final Player target;
        private final Telegraph mark;
        private Location place;
        private int left;

        private Feather(Player target, Location place, Telegraph mark, int left) {
            this.target = target;
            this.place = place;
            this.mark = mark;
            this.left = left;
        }
    }

    private final StrixBoss her;
    private final Shots shots;
    private final int warning;
    private final List<Feather> feathers = new ArrayList<>();
    private int age;

    /**
     * @param shots what flies in the fight
     * @param ahead how many ticks before a blow its mark appears right now
     */
    StrixRain(@NotNull StrixBoss her, @NotNull Shots shots, int ahead) {
        this.her = her;
        this.shots = shots;
        warning = Math.max(STAYS, Math.min(WARNING, ahead));
    }

    /** @return whether the last feather has landed */
    boolean tick(@NotNull List<Player> players) {
        if (age < TICKS && age % GAP == 0) players.forEach(this::drop);
        age++;
        // Those of the same moment count as one hit for whoever stands close to somebody else.
        Set<Player> hit = new HashSet<>();
        feathers.removeIf(feather -> {
            if (!players.contains(feather.target)) {
                feather.mark.close();
                return true;
            }
            feather.left--;
            if (feather.left >= STAYS) {
                feather.place = below(feather.target);
                feather.mark.move(feather.place);
            }
            if (feather.left == STAYS) shots.fly(Shots.Kind.FEATHER, feather.place.clone().add(0, HIGH, 0), feather.place, STAYS, 0);
            if (feather.left > 0) return false;
            land(feather.place);
            for (Player player : players) if (Blasts.Area.circle(feather.place, RADIUS).hits(player)) hit.add(player);
            return true;
        });
        hit.forEach(player -> her.nip(player, DAMAGE));
        return age >= TICKS && feathers.isEmpty();
    }

    private void drop(Player player) {
        Location place = below(player);
        feathers.add(new Feather(player, place, Telegraph.circle(place, RADIUS).by(her.getBukkitLivingEntity()).onlyFor(player::equals)
                .style(TelegraphStyle.STEEL).charge(warning).show(), warning));
    }

    private Location below(Player player) {
        Location below = player.getLocation();
        below.setY(her.middle().getY());
        return below;
    }

    private void land(Location place) {
        place.getWorld().playSound(Sound.sound(LANDS, Sound.Source.HOSTILE, 1.2f, 0.7f), place.getX(), place.getY(), place.getZ());
        place.getWorld().spawnParticle(Particle.BLOCK, place.clone().add(0, 0.2, 0), 12, 0.4, 0.1, 0.4, Material.SAND.createBlockData());
    }

    /** What has not landed yet hurts nobody. */
    void close() {
        feathers.forEach(feather -> feather.mark.close());
        feathers.clear();
    }
}
