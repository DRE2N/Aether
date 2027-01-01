package de.erethon.aether.creature.boss;

import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * What a boss shoots up into the air, and what then comes down one after the other, each time on somebody else. The circle
 * lies where that player has just stood and does not follow them, so whoever keeps walking is safe without a dodge.
 */
final class Rain {

    static final int COUNT = 20;
    /** From one that goes up to the next. */
    static final int RISE_GAP = 2;
    /** From the first that goes up to the first circle. */
    static final int FALLS = 40;
    static final int FALL_GAP = 6;
    /** From the circle until it strikes. */
    static final int WARNING = 26;
    static final double RADIUS = 1.8;
    /** From the first that goes up until the last one has landed. */
    static final int TICKS = FALLS + (COUNT - 1) * FALL_GAP + WARNING;
    private static final double JUMP = 4;

    private final ActionBoss boss;
    private final TelegraphStyle style;
    private final TelegraphVolume light;
    private final Consumer<Location> falls;
    private final BiConsumer<Location, List<Player>> landed;
    private final Blasts blasts = new Blasts();
    /** When each of those that are up in the air comes down. */
    private final List<Integer> up = new ArrayList<>();
    private int age;

    /**
     * @param falls  gets the place as soon as its circle appears
     * @param landed gets the place and everybody who stands there
     */
    Rain(@NotNull ActionBoss boss, @NotNull TelegraphStyle style, @NotNull TelegraphVolume light, @NotNull Consumer<Location> falls, @NotNull BiConsumer<Location, List<Player>> landed) {
        this.boss = boss;
        this.style = style;
        this.light = light;
        this.falls = falls;
        this.landed = landed;
    }

    /**
     * To be called every tick while the boss shoots.
     *
     * @param tick 0 for the first one
     * @return the number of the one that goes up right now, or -1
     */
    int shoot(int tick) {
        int number = number(tick);
        if (number >= 0) up.add(age + FALLS + number * (FALL_GAP - RISE_GAP));
        return number;
    }

    static int number(int tick) {
        return tick >= 0 && tick % RISE_GAP == 0 && tick / RISE_GAP < COUNT ? tick / RISE_GAP : -1;
    }

    /** To be called every tick with everybody who takes part. */
    void tick(@NotNull List<Player> players) {
        age++;
        up.removeIf(at -> {
            if (at > age) return false;
            if (!players.isEmpty()) fall(players.get(ThreadLocalRandom.current().nextInt(players.size())));
            return true;
        });
        blasts.tick(players);
    }

    private void fall(Player target) {
        Location place = ground(target);
        blasts.strike(boss.getBukkitLivingEntity(), Blasts.Area.circle(place, RADIUS), style, WARNING, light, hit -> landed.accept(place, hit));
        falls.accept(place);
    }

    /** Below somebody who jumps, or the circle would hang in the air. */
    private static Location ground(Player player) {
        Location place = player.getLocation();
        RayTraceResult below = player.getWorld().rayTraceBlocks(place.clone().add(0, 0.1, 0), new Vector(0, -1, 0), JUMP, FluidCollisionMode.NEVER, true);
        if (below != null) place.setY(below.getHitPosition().getY());
        return place;
    }

    boolean isEmpty() {
        return up.isEmpty() && blasts.isEmpty();
    }

    /** What has not landed yet hurts nobody. */
    void clear() {
        up.clear();
        blasts.clear();
    }
}
