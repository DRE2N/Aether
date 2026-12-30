package de.erethon.aether.creature.boss;

import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static de.erethon.aether.creature.boss.StrixMoves.*;

/**
 * She rises and dives across the arena, once for every way, each through another player. The way follows them, stands
 * still for a moment and then she comes. After the last one she crashes and lies there.
 */
final class StrixDive {

    private enum Stage { TAKEOFF, AIM, FLIGHT }

    private static final Key WINGS = Key.key("entity.ender_dragon.flap");
    private static final Key RUSH = Key.key("item.trident.riptide_3");
    private static final int DIVES = 3;
    /** From the end of one dive until the next way appears. */
    private static final int TURNS = 14;
    private static final int WARNING = 20;
    /** The way stands still for that long before she comes. */
    static final int STAYS = 12;
    private static final int FLIGHT = 14;
    private static final double WIDTH = 6;
    private static final double DAMAGE = 0.55;
    private static final double REACH = 19;
    private static final double HIGH = 9;
    private static final double LOW = 0.3;
    /** Where the last one ends, seen from the middle. */
    private static final double CRASH_REACH = 12;

    private final StrixBoss her;
    private final Location middle;
    private final int warning;
    private final List<Player> targets = new ArrayList<>();
    private final Set<Player> struck = new HashSet<>();
    private Stage stage = Stage.TAKEOFF;
    private int tick;
    private int dives;
    private Location from;
    private Vector way;
    private List<Location> path = List.of();
    private Player target;
    private Telegraph mark;

    /** @param ahead how many ticks before a blow its mark appears right now */
    StrixDive(@NotNull StrixBoss her, int ahead) {
        this.her = her;
        middle = her.middle();
        warning = Math.min(WARNING, ahead);
        from = her.getBukkitEntity().getLocation();
        her.standBy();
        her.gesture("takeoff", 4);
    }

    /** @return whether it is over and she lies on the ground */
    boolean tick(@NotNull List<Player> players) {
        tick++;
        switch (stage) {
            case TAKEOFF -> takeOff(players);
            case AIM -> aim(players);
            case FLIGHT -> {
                return fly(players);
            }
        }
        her.omen.show(Component.translatable("aether.strix.dive"), OmenBar.Mood.DANGER, 1 - (double) dives / DIVES);
        return false;
    }

    private void takeOff(List<Player> players) {
        if (tick < TAKEOFF_OFF) return;
        if (tick == TAKEOFF_OFF) {
            her.hover(true);
            her.play(WINGS, 1.6f, 0.6f);
        }
        her.fly(from.clone().add(0, HIGH * soft((double) (tick - TAKEOFF_OFF) / (TAKEOFF - TAKEOFF_OFF)), 0));
        if (tick >= TAKEOFF) turn(players);
    }

    private void turn(List<Player> players) {
        stage = Stage.AIM;
        tick = 0;
        from = her.getBukkitEntity().getLocation();
        if (targets.isEmpty()) {
            targets.addAll(players);
            Collections.shuffle(targets);
        }
        target = targets.removeFirst();
        way = diveWay(middle, target.getLocation(), ThreadLocalRandom.current().nextDouble(-1, 1));
        struck.clear();
        her.pose("glide", 4);
    }

    private void aim(List<Player> players) {
        int left = TURNS + warning - tick;
        if (left >= STAYS || path.isEmpty()) {
            if (!players.contains(target)) target = players.getFirst();
            path = dive(middle, target.getLocation(), way, REACH);
        }
        Location start = path.getFirst();
        if (tick == TURNS) {
            mark = Telegraph.lane(start, way, 2 * REACH, WIDTH).by(her.getBukkitLivingEntity()).style(TelegraphStyle.STEEL).charge(warning + FLIGHT / 2).show();
            her.play(WINGS, 1.4f, 0.8f);
        } else if (mark != null && left >= STAYS) mark.move(start.clone().add(path.getLast()).multiply(0.5));
        her.face(yaw(way));
        her.fly(between(from, start.clone().add(0, HIGH, 0), soft((double) tick / (TURNS + warning - 4)), 2));
        if (left > 0) return;
        stage = Stage.FLIGHT;
        tick = 0;
        her.pose("dive", 3);
        her.play(RUSH, 1.6f, 0.6f);
    }

    private boolean isLast() {
        return dives == DIVES - 1;
    }

    private boolean fly(List<Player> players) {
        Location start = path.getFirst(), end = path.getLast();
        double before = (double) (tick - 1) / FLIGHT, part = Math.min(1, (double) tick / FLIGHT);
        // Down at once, along the ground, and up again at the other side.
        double up = LOW + HIGH * Math.pow(1 - Math.min(1, part / 0.3), 2) + (isLast() ? 0 : HIGH * soft((part - 0.75) / 0.25));
        her.fly(between(start, end, part * (isLast() ? crashAt() : 1), 0).add(0, up, 0));
        double shorter = isLast() ? crashAt() : 1;
        strike(players, start, before * shorter, part * shorter);
        if (isLast() && tick == FLIGHT - CRASH_AT) {
            her.endScene();
            her.begin("crash", 3);
        }
        if (tick < FLIGHT) return false;
        mark = null;
        path = List.of();
        if (++dives >= DIVES) {
            her.touchDown();
            return true;
        }
        turn(players);
        return false;
    }

    /** She does not end up in the wall. */
    private static double crashAt() {
        return (REACH + CRASH_REACH) / (2 * REACH);
    }

    /** Everybody is hit in the moment in which she passes, so that the way is as safe behind her as it looks. */
    private void strike(List<Player> players, Location start, double before, double part) {
        for (Player player : players) {
            if (Math.abs(player.getY() - middle.getY()) > 4) continue;
            Vector there = player.getLocation().toVector().subtract(start.toVector());
            double along = there.dot(way) / (2 * REACH), aside = Math.abs(there.getX() * way.getZ() - there.getZ() * way.getX());
            boolean passed = along > before - 0.02 && along <= part + 0.02;
            if (passed && aside <= WIDTH / 2 + 0.3 && struck.add(player)) her.hurt(player, DAMAGE, 1);
        }
    }

    void close() {
        if (mark != null) mark.close();
        her.touchDown();
    }
}
