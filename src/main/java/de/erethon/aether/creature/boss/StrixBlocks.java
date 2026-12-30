package de.erethon.aether.creature.boss;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Blocks that somebody changes for a while. They remember what was there before. */
final class StrixBlocks {

    private final Map<Block, BlockData> before = new LinkedHashMap<>();

    void set(@NotNull Block block, @NotNull Material material) {
        set(block, material.createBlockData());
    }

    void set(@NotNull Block block, @NotNull BlockData data) {
        before.putIfAbsent(block, block.getBlockData());
        block.setBlockData(data, false);
    }

    boolean has(@NotNull Block block) {
        return before.containsKey(block);
    }

    /** Puts some of them back. */
    void restore(@NotNull Collection<Block> blocks) {
        for (Block block : blocks) {
            BlockData old = before.remove(block);
            if (old != null) block.setBlockData(old, false);
        }
    }

    void restore() {
        restore(List.copyOf(before.keySet()));
    }
}
