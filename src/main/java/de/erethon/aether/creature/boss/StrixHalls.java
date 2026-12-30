package de.erethon.aether.creature.boss;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Where things are in the three halls of Strix, which stand on top of each other. The library is the lowest and has the
 * only door. Everything is measured from the middle of the floor of a hall, and angles go clockwise from the north. The
 * numbers have to match the chamber, see tools/chambers/raids/strix.py of Ariadne.
 */
final class StrixHalls {

    static final int LIBRARY = 0;
    static final int COURT = 1;
    static final int ARENA = 2;
    static final int COUNT = 3;
    /** From the floor of one hall to that of the next. */
    static final int APART = 20;
    /** The floor is free up to there. */
    static final double RADIUS = 22;
    /** The six places where a trial can put something. */
    static final List<Integer> PLACES = List.of(30, 90, 150, 210, 270, 330);
    static final double PLACE_RADIUS = 17;
    static final List<Integer> NICHES = List.of(45, 90, 135, 225, 270, 315);
    static final double NICHE_RADIUS = 24;
    /** The niches of the two that ever wake. */
    static final int BAILIFF = 90;
    static final int FIGURINE = 270;

    /** Whoever is further away than this has left the hall, for example through the door. */
    private static final double OUTSIDE = 26.5;
    /** The way in with everything around it. */
    private static final double SURROUNDINGS = 45;
    private static final double BELOW = 4;
    /** Where players stand when they are brought in: in front of the door, in a row. */
    private static final double ENTRY = 16;
    private static final double SHOULDER = 1.5;
    /** Nobody may end up in something that stands at the wall. */
    private static final double MARGIN = 2.5;

    private static final int DOOR_HALF = 2;
    private static final int DOOR_HEIGHT = 6;
    private static final int DOOR_FROM = 23;
    /** The door is that thick. */
    private static final int DOOR_TO = 24;

    private final Location library;

    /** @param library the middle of the floor of the lowest hall */
    StrixHalls(@NotNull Location library) {
        this.library = new Location(library.getWorld(), Math.floor(library.getX()) + 0.5, library.getY(), Math.floor(library.getZ()) + 0.5);
    }

    /** The middle of the floor of a hall. */
    Location middle(int hall) {
        return library.clone().add(0, hall * APART, 0);
    }

    boolean isLoaded() {
        return library.isWorldLoaded();
    }

    World world() {
        return library.getWorld();
    }

    /** Whether somebody is in one of the halls without a door. */
    boolean isAbove(Location place) {
        return place.getY() - library.getY() > APART - BELOW;
    }

    static Vector way(double angle) {
        return new Vector(Math.sin(Math.toRadians(angle)), 0, -Math.cos(Math.toRadians(angle)));
    }

    /** A place at an angle and a distance from the middle of a hall. It looks towards the middle. */
    static Location at(Location middle, double angle, double radius) {
        Location place = middle.clone().add(way(angle).multiply(radius));
        place.setYaw((float) angle);
        return place;
    }

    /** Where she sits. She looks to the south. */
    static Location perch(Location middle) {
        Location perch = middle.clone().add(0, 6, -19);
        perch.setRotation(0, 0);
        return perch;
    }

    /** Whether somebody is on the floor of a hall, and not in front of its door. */
    boolean isIn(int hall, Location place) {
        double up = place.getY() - middle(hall).getY();
        return flat(place) <= OUTSIDE && place.getZ() - library.getZ() < DOOR_FROM && up > -BELOW && up < APART - BELOW;
    }

    /** The place on the floor of a hall below another, not too close to the wall. */
    Location onFloor(int hall, Location place) {
        Location floor = within(place, hall);
        floor.setRotation(place.getYaw(), 0);
        return floor;
    }

    /** Whether a place belongs to these halls, no matter to which of them. */
    boolean contains(Location place) {
        double up = place.getY() - library.getY();
        return flat(place) <= SURROUNDINGS && up > -BELOW && up < COUNT * APART + BELOW;
    }

    private double flat(Location place) {
        return Math.hypot(place.getX() - library.getX(), place.getZ() - library.getZ());
    }

    /**
     * Everybody in the halls and in front of the door, together with those who have fallen, because they have to be brought
     * along as well. Those who only watch are left alone.
     */
    List<Player> everybody() {
        List<Player> everybody = new ArrayList<>();
        for (Player player : library.getWorld().getPlayers()) {
            if (player.isDead() || player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) continue;
            if (contains(player.getLocation())) everybody.add(player);
        }
        return everybody;
    }

    /** Brings players to the same place in another hall. Those who were in front of the door stand behind it. */
    void bring(Collection<Player> players, int hall) {
        int outside = 0;
        for (Player player : players) {
            Location from = player.getLocation();
            boolean stands = from.getZ() - library.getZ() < DOOR_FROM && flat(from) <= OUTSIDE;
            Location to = stands ? within(from, hall) : entry(hall, outside++);
            player.setFallDistance(0);
            player.setVelocity(new Vector());
            player.teleport(to);
        }
    }

    private Location within(Location from, int hall) {
        Location middle = middle(hall);
        Vector away = from.toVector().subtract(library.toVector()).setY(0);
        double most = RADIUS - MARGIN;
        if (away.length() > most) away.normalize().multiply(most);
        Location to = middle.add(away);
        to.setRotation(from.getYaw(), from.getPitch());
        return to;
    }

    /** Beside each other in front of the door, looking at her. */
    private Location entry(int hall, int number) {
        double aside = (number + 1) / 2 * (number % 2 == 0 ? SHOULDER : -SHOULDER);
        Location to = middle(hall).add(aside, 0, ENTRY);
        to.setRotation(180, 0);
        return to;
    }

    /** Only takes the place of air. It can be closed again at any time, and one that somebody left behind is taken over. */
    void closeDoor() {
        for (Block block : door()) if (block.isEmpty()) block.setType(material(block), false);
    }

    void openDoor() {
        for (Block block : door()) if (block.getType() == material(block)) block.setType(Material.AIR, false);
    }

    private Material material(Block block) {
        int up = block.getY() - library.getBlockY(), aside = Math.abs(block.getX() - library.getBlockX());
        return up == 2 && aside == 1 ? Material.GOLD_BLOCK : aside == DOOR_HALF || up == 0 || up == DOOR_HEIGHT - 1 ? Material.DARK_OAK_WOOD : Material.DARK_OAK_PLANKS;
    }

    private List<Block> door() {
        List<Block> blocks = new ArrayList<>();
        for (int x = -DOOR_HALF; x <= DOOR_HALF; x++) {
            for (int y = 0; y < DOOR_HEIGHT; y++) {
                for (int z = DOOR_FROM; z <= DOOR_TO; z++) {
                    Location place = library.clone().add(x, y, z);
                    // She can also be gone because nobody is near any more.
                    if (place.isChunkLoaded()) blocks.add(place.getBlock());
                }
            }
        }
        return blocks;
    }
}
