package de.erethon.aether.creature.boss;

import de.erethon.spellbook.spells.vfx.BlockBurst;
import de.erethon.spellbook.spells.vfx.ModelProp;
import net.kyori.adventure.key.Key;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The walls between the duels. They rise out of the sand and sink back into it, have doors, and turn to glass for some
 * players without anybody else seeing that. Everything is built with the blocks of the trial, which puts them back.
 */
final class StrixGamesWalls {

    /** From the first block to the last grating. */
    static final int RISE = 34;
    /** Until nothing is left of them. */
    static final int SINK = 30;

    private static final Key GRINDS = Key.key("block.grindstone.use");
    private static final Key LANDS = Key.key("block.deepslate_bricks.place");
    private static final Key RATTLES = Key.key("block.chain.place");
    private static final Key GLASS_SOUND = Key.key("block.amethyst_block.resonate");
    private static final String GRATE = "strix_gate";
    private static final int GRATE_TICKS = 16;
    /** The model is below the ground by then, and would stand there again a moment later. */
    private static final int GRATE_GONE = 15;
    private static final int LAYER_RISES = 4;
    private static final int LAYER_SINKS = 2;
    /** They are there at once, so that nobody can step into what is rising. */
    private static final int FIRST_LAYERS = 2;
    /** From there on nobody on the ground sees what happens behind it, only what is above. */
    private static final int CROWN = 3;
    private static final Material GLASS = Material.GLASS;

    private final StrixGames games;
    private final StrixGamesPlan plan;
    private final Location middle;
    private final List<StrixGamesPlan.Cell> stone;
    private final List<ModelProp> grates = new ArrayList<>();
    /** Blocks that belong to a wall right now, without those of open doors. */
    private final Map<Block, BlockData> walls = new HashMap<>();
    private final Set<UUID> watchers = new HashSet<>();
    private boolean up;

    StrixGamesWalls(@NotNull StrixGames games, @NotNull StrixGamesPlan plan, @NotNull Location middle) {
        this.games = games;
        this.plan = plan;
        this.middle = middle;
        stone = plan.stone();
    }

    private Block block(StrixGamesPlan.Cell cell) {
        return middle.clone().add(cell.x(), cell.up(), cell.z()).getBlock();
    }

    /** Whatever is part of the arena stays. Its light is invisible and comes back afterwards. */
    private static boolean isFree(Block block) {
        return block.isEmpty() || block.getType() == Material.LIGHT;
    }

    // -- Up and down

    void rise() {
        if (up || !plan.isDivided()) return;
        up = true;
        for (StrixGamesPlan.Cell cell : plan.sheet()) {
            Block block = block(cell);
            if (isFree(block)) games.blocks().set(block, Material.BARRIER);
        }
        // Nobody jumps over them or into them while they rise.
        for (StrixGamesPlan.Cell cell : stone) {
            Block block = block(cell);
            if (cell.up() >= FIRST_LAYERS && isFree(block)) games.blocks().set(block, Material.BARRIER);
        }
        for (int layer = 0; layer < StrixGamesPlan.HEIGHT; layer++) {
            int now = layer;
            if (layer < FIRST_LAYERS) build(now);
            else games.later((layer - FIRST_LAYERS + 1) * LAYER_RISES, () -> build(now));
        }
        games.later((StrixGamesPlan.HEIGHT - FIRST_LAYERS) * LAYER_RISES + 1, this::raiseGrates);
        games.play(GRINDS, 1.2f, 0.5f);
    }

    private void build(int layer) {
        for (StrixGamesPlan.Cell cell : stone) {
            if (cell.up() != layer) continue;
            Block block = block(cell);
            if (isFree(block) || games.blocks().has(block)) set(block, material(cell).createBlockData());
        }
        dust();
        games.play(LANDS, 1, 0.5f);
    }

    private void set(Block block, BlockData data) {
        games.blocks().set(block, data);
        walls.put(block, data);
    }

    private static Material material(StrixGamesPlan.Cell cell) {
        double away = Math.hypot(cell.x(), cell.z());
        if (away <= StrixGamesPlan.PLINTH) {
            if (cell.up() == StrixGamesPlan.PLINTH_HEIGHT - 1) return away > StrixGamesPlan.PLINTH - 1.2 ? Material.CHISELED_SANDSTONE : Material.CUT_RED_SANDSTONE;
            return cell.up() == 0 ? Material.CUT_RED_SANDSTONE : Material.SMOOTH_SANDSTONE;
        }
        if (cell.up() == 0 || cell.up() == StrixGamesPlan.HEIGHT - 1) return Material.CUT_RED_SANDSTONE;
        return Math.floorMod(cell.x() * 7 + cell.up() * 3 + cell.z() * 5, 9) < 2 ? Material.CUT_SANDSTONE : Material.SMOOTH_SANDSTONE;
    }

    private void dust() {
        for (int wall = 0; wall < plan.walls().size(); wall++) {
            for (StrixGamesPlan.Spot spot : plan.grates(wall)) {
                BlockBurst.show(games.her.getBukkitLivingEntity(), middle.clone().add(spot.x(), 0.3, spot.z()), Material.SAND, 14, 1.3, 0.2);
            }
        }
    }

    private void raiseGrates() {
        List<Double> walls = plan.walls();
        for (int wall = 0; wall < walls.size(); wall++) {
            for (StrixGamesPlan.Spot spot : plan.grates(wall)) {
                Location place = middle.clone().add(spot.x(), StrixGamesPlan.HEIGHT, spot.z());
                place.setRotation((float) (walls.get(wall) + 90), 0);
                ModelProp grate = games.prop(GRATE, place, 1);
                // It has been written down by then.
                if (grate == null) return;
                grate.play("rise", GRATE_TICKS, "idle");
                grates.add(grate);
            }
        }
        games.play(RATTLES, 1.3f, 0.5f);
    }

    /** They can sink in the middle of rising as well. */
    void sink() {
        if (!up) return;
        up = false;
        watchers.clear();
        grates.forEach(grate -> grate.play("sink", GRATE_TICKS, "idle"));
        games.later(GRATE_GONE, () -> {
            grates.forEach(ModelProp::remove);
            grates.clear();
        });
        games.play(GRINDS, 1.2f, 0.6f);
        List<StrixGamesPlan.Cell> sheet = plan.sheet();
        games.later(GRATE_GONE, () -> games.blocks().restore(sheet.stream().map(this::block).toList()));
        for (int layer = StrixGamesPlan.HEIGHT - 1; layer >= 0; layer--) {
            int now = layer;
            games.later(GRATE_GONE + (StrixGamesPlan.HEIGHT - layer) * LAYER_SINKS, () -> {
                games.blocks().restore(stone.stream().filter(cell -> cell.up() == now).map(this::block).toList());
                if (now % 2 == 0) dust();
            });
        }
        walls.clear();
    }

    // -- Doors

    void open(@NotNull StrixGamesPlan.Door door) {
        List<Block> blocks = door.cells().stream().map(this::block).filter(walls::containsKey).toList();
        games.blocks().restore(blocks);
        for (Block block : blocks) {
            BlockBurst.show(games.her.getBukkitLivingEntity(), block.getLocation().add(0.5, 0.5, 0.5), walls.remove(block), 5, 0.3, 0.3);
        }
        Location place = middle.clone().add(door.step().x(), 0, door.step().z());
        games.play(place, GRINDS, 2, 0.8f);
        games.play(place, RATTLES, 2, 0.6f);
    }

    void shut(@NotNull StrixGamesPlan.Door door) {
        if (!up) return;
        Map<Block, BlockData> back = new HashMap<>();
        for (StrixGamesPlan.Cell cell : door.cells()) {
            Block block = block(cell);
            if (!isFree(block)) continue;
            set(block, material(cell).createBlockData());
            back.put(block, GLASS.createBlockData());
        }
        games.play(middle.clone().add(door.step().x(), 0, door.step().z()), LANDS, 2, 0.5f);
        // The others have seen a real wall appear.
        games.later(1, () -> games.players().stream().filter(this::isWatching).forEach(player -> show(player, back)));
    }

    // -- Glass

    boolean isWatching(@NotNull Player player) {
        return watchers.contains(player.getUniqueId());
    }

    /** For this player all walls are made of glass, or real again. Nobody else sees that. */
    void watch(@NotNull Player player, boolean watches) {
        if (!up || watches == isWatching(player)) return;
        if (watches) {
            watchers.add(player.getUniqueId());
            show(player, glass(0));
            games.play(player.getLocation(), GLASS_SOUND, 1, 1.2f);
        } else {
            watchers.remove(player.getUniqueId());
            show(player, walls);
        }
    }

    /** Above their heads the walls are made of glass for a moment, so that everybody sees her. */
    void crown(boolean glass) {
        if (!up) return;
        Map<Block, BlockData> crown = glass ? glass(CROWN) : new HashMap<>(walls);
        crown.keySet().removeIf(block -> block.getY() - middle.getBlockY() < CROWN);
        games.players().stream().filter(player -> !isWatching(player)).forEach(player -> show(player, crown));
    }

    private static void show(Player player, Map<Block, BlockData> blocks) {
        Map<Location, BlockData> seen = new HashMap<>();
        blocks.forEach((block, data) -> seen.put(block.getLocation(), data));
        player.sendMultiBlockChange(seen);
    }

    private Map<Block, BlockData> glass(int from) {
        BlockData data = GLASS.createBlockData();
        Map<Block, BlockData> glass = new HashMap<>();
        for (Block block : walls.keySet()) if (block.getY() - middle.getBlockY() >= from) glass.put(block, data);
        return glass;
    }
}
