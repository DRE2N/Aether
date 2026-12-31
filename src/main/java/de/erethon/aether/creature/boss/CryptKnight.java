package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Sound;
import org.bukkit.World;

/** A dead knight that Algatus has raised. */
public class CryptKnight extends BossHelper {

    private static final int RISE_TICKS = 34;
    private static final Blow SLASH = new Blow("slash", 26, 12, 24, 2, 2.2, 2.6, 0.06, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.7f);

    protected CryptKnight(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public CryptKnight(NPCData data, World world) {
        this(data, world, null);
    }

    public CryptKnight(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, RISE_TICKS, SLASH);
    }
}
