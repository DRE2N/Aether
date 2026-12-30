package de.erethon.aether.creature.boss;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Numbers in the air above the pans and above everybody who counts. */
final class StrixScalesNumbers {

    private static final int GLIDE_TICKS = 2;

    private static final class Entry {
        private TextDisplay display;
        private int number;
        private TextColor color;
    }

    private final Map<Object, Entry> entries = new HashMap<>();
    private final Set<Object> kept = new HashSet<>();

    /** Whatever is not shown again until {@link #tick} is taken away. */
    void show(@NotNull Object key, @NotNull Location place, int number, @NotNull TextColor color, float size) {
        kept.add(key);
        Location upright = place.clone();
        upright.setRotation(0, 0);
        Entry entry = entries.computeIfAbsent(key, any -> new Entry());
        if (entry.display == null || !entry.display.isValid()) {
            entry.color = null;
            entry.display = upright.getWorld().spawn(upright, TextDisplay.class, made -> {
                made.setPersistent(false);
                made.setBillboard(Display.Billboard.CENTER);
                made.setBrightness(new Display.Brightness(15, 15));
                made.setBackgroundColor(Color.fromARGB(0));
                made.setShadowed(true);
                made.setViewRange(2);
                made.setTeleportDuration(GLIDE_TICKS);
                made.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size, size, size), new Quaternionf()));
            });
        } else if (!entry.display.getLocation().equals(upright)) {
            entry.display.teleport(upright);
        }
        if (number == entry.number && color.equals(entry.color)) return;
        entry.number = number;
        entry.color = color;
        entry.display.text(Component.text(number, color, TextDecoration.BOLD));
    }

    void tick() {
        entries.entrySet().removeIf(entry -> {
            if (kept.contains(entry.getKey())) return false;
            entry.getValue().display.remove();
            return true;
        });
        kept.clear();
    }

    void clear() {
        entries.values().forEach(entry -> entry.display.remove());
        entries.clear();
        kept.clear();
    }
}
