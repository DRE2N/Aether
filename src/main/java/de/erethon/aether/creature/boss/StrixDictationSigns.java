package de.erethon.aether.creature.boss;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** The signs of the {@link StrixDictation} that float in the library, and the ink that falls there. */
final class StrixDictationSigns {

    /**
     * Each has its own silhouette, colour and brightness, and its own instrument. The tones get higher from the first to the
     * last. The pictures come from tools/boss-signs/strix_dictation.py.
     */
    enum Sign {
        HEART("heart", '\ue702', "guitar", 1),
        HOURGLASS("hourglass", '\ue705', "banjo", 0.75f),
        KEY("key", '\ue704', "iron_xylophone", 1.12f),
        MOON("moon", '\ue700', "flute", 0.84f),
        LEAF("leaf", '\ue703', "cow_bell", 1.5f),
        STAR("star", '\ue701', "chime", 1.26f);

        private final String model;
        private final char glyph;
        private final Key tone;
        private final float pitch;

        Sign(String model, char glyph, String instrument, float pitch) {
            this.model = model;
            this.glyph = glyph;
            this.tone = Key.key("block.note_block." + instrument);
            this.pitch = pitch;
        }

        @NotNull Key tone() {
            return tone;
        }

        float pitch() {
            return pitch;
        }
    }

    private static final String BLANK = "blank";
    private static final char BLANK_GLYPH = '\ue706';
    private static final Key FONT = Key.key("aether", "strix_dictation");
    private static final int GROW_TICKS = 5;
    private static final int GLIDE_TICKS = 2;
    private static final float DROP_SIZE = 0.7f;

    private final List<Display> shown = new ArrayList<>();

    /** The signs that have been found so far, followed by a mark for each that is missing. For a line of text. */
    static @NotNull Component line(@NotNull List<Sign> found, int length) {
        TextComponent.Builder line = Component.text().font(FONT).color(NamedTextColor.WHITE);
        for (int i = 0; i < length; i++) line.append(Component.text((i == 0 ? "" : " ") + (i < found.size() ? found.get(i).glyph : BLANK_GLYPH)));
        return line.build();
    }

    /**
     * Always turned towards whoever looks at it.
     *
     * @param sign null for a step that is still missing
     */
    @NotNull ItemDisplay show(@NotNull Location place, @Nullable Sign sign, float size) {
        ItemDisplay display = place.getWorld().spawn(place, ItemDisplay.class, made -> {
            made.setPersistent(false);
            made.setItemStack(item(sign));
            made.setBillboard(Display.Billboard.CENTER);
            made.setTeleportDuration(GLIDE_TICKS);
            made.setBrightness(new Display.Brightness(15, 15));
            made.setViewRange(2);
            made.setTransformation(sized(size));
        });
        shown.add(display);
        return display;
    }

    void change(@NotNull ItemDisplay display, @Nullable Sign sign) {
        display.setItemStack(item(sign));
    }

    void resize(@NotNull ItemDisplay display, float size) {
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(GROW_TICKS);
        display.setTransformation(sized(size));
    }

    /** A drop of ink in the air. */
    @NotNull BlockDisplay drop(@NotNull Location place, int fallTicks) {
        BlockDisplay drop = place.getWorld().spawn(place, BlockDisplay.class, made -> {
            made.setPersistent(false);
            made.setBlock(Material.BLACK_CONCRETE.createBlockData());
            made.setViewRange(2);
            made.setTeleportDuration(fallTicks);
            made.setTransformation(new Transformation(new Vector3f(-DROP_SIZE / 2, 0, -DROP_SIZE / 2), new Quaternionf(), new Vector3f(DROP_SIZE, 2 * DROP_SIZE, DROP_SIZE), new Quaternionf()));
        });
        shown.add(drop);
        return drop;
    }

    void remove(@Nullable Display display) {
        if (display == null) return;
        shown.remove(display);
        display.remove();
    }

    /** Whatever is still in the air never lands. */
    void stopInk() {
        shown.removeIf(display -> {
            if (!(display instanceof BlockDisplay)) return false;
            display.remove();
            return true;
        });
    }

    void clear() {
        shown.forEach(Display::remove);
        shown.clear();
    }

    private static ItemStack item(@Nullable Sign sign) {
        ItemStack item = new ItemStack(Material.PAPER);
        item.editMeta(meta -> meta.setItemModel(new NamespacedKey("aether", "strix_dictation_" + (sign == null ? BLANK : sign.model))));
        return item;
    }

    private static Transformation sized(float size) {
        return new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size, size, size), new Quaternionf());
    }
}
