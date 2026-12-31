package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Sound;
import org.bukkit.World;

/** A small spider that jumps out of an egg of the Broodmother. */
public class Spiderling extends BossHelper {

    private static final int RISE_TICKS = 12;
    private static final Blow BITE = new Blow("bite", 14, 8, 28, 1.5, 2.1, 2.5, 0.05, Sound.ENTITY_SPIDER_HURT, 1.9f);
    private static final double HOP = 0.28;

    protected Spiderling(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public Spiderling(NPCData data, World world) {
        this(data, world, null);
    }

    public Spiderling(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, RISE_TICKS, BITE);
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        double way = random.nextDouble() * 2 * Math.PI;
        setDeltaMovement(Math.cos(way) * HOP, HOP, Math.sin(way) * HOP);
    }
}
