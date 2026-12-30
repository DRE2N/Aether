package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import net.kyori.adventure.key.Key;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

import static de.erethon.aether.creature.boss.StrixPorcelainMoves.*;

/** The heavy gladiator with shield and short sword. He stays close, and his shield opens the way for him. */
public class StrixMurmillo extends StrixPorcelainGladiator {

    private static final Key SHIELD = Key.key("item.shield.block");

    /** In blocks, for the size he has in the game. */
    private static final EntityDimensions BODY = EntityDimensions.scalable(1.4f, 2.9f);

    protected StrixMurmillo(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public StrixMurmillo(NPCData data, World world) {
        this(data, world, null);
    }

    public StrixMurmillo(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, MURMILLO);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return BODY;
    }

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        if (move.animation().equals("bash") && frame == BASH_AT) halt();
    }

    @Override
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
        if (move.animation().equals("bash")) sound(SHIELD, 1.6f, 0.6f);
    }
}
