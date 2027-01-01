package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import de.erethon.spellbook.spells.vfx.SkillLook;
import de.erethon.spellbook.spells.vfx.SkillModel;
import net.kyori.adventure.key.Key;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import static de.erethon.aether.creature.boss.StrixPorcelainMoves.*;

/**
 * The heavy gladiator with shield and short sword. He stays close, and his shield opens the way for him. Whoever keeps away
 * is run over by it, but if he misses he slips. Now and then he hides behind it, and then only his back can be hurt.
 */
public class StrixMurmillo extends StrixPorcelainGladiator {

    private static final Key SHIELD = Key.key("item.shield.block");
    private static final Key SHIELD_DOWN = Key.key("block.heavy_core.place");
    private static final Key SLIPS = Key.key("block.sand.break");
    private static final double SHIELD_AHEAD = 1.1;
    private static final int BOUNCE_GAP = 3;
    /** Hits in his back count for so much more while he only looks after his front. */
    private static final double EXPOSED = 2;
    /** After running into somebody he stands again at once. */
    private static final int COLLECTS_HIMSELF = 10;

    /** In blocks, for the size he has in the game. */
    private static final EntityDimensions BODY = EntityDimensions.scalable(1.4f, 2.9f);

    /** The last tick in which his shield stood in the sand. */
    private int guarded = -2;
    private int bouncedAt;
    private boolean fromBehind;
    private boolean ranInto;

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
        switch (move.animation()) {
            case "bash" -> {
                if (frame == BASH_AT) halt();
            }
            case "rush" -> rush(frame);
            case "guard" -> {
                if (frame == GUARD_FROM) sound(SHIELD_DOWN, 2, 0.7f);
                if (frame >= GUARD_FROM && frame < GUARD_UNTIL) guarded = tickCount;
            }
            default -> { }
        }
    }

    private void rush(int frame) {
        if (frame == 0) ranInto = false;
        if (frame == RUSH_AT) halt();
        if (frame != RUSH_SLIPS) return;
        if (ranInto) {
            gesture("idle", 6);
            holdBack(COLLECTS_HIMSELF);
            return;
        }
        sound(SLIPS, 2, 0.6f);
        sound(CRACK, 1.6f, 0.8f);
        StrixPorcelainShards.dust(getBukkitLivingEntity(), chest(), 14, 0.6);
        lieOpen(RUSH_TICKS - RUSH_SLIPS);
    }

    @Override
    protected void onHit(@NotNull BossMove move, @NotNull Player player) {
        if (move.animation().equals("rush")) ranInto = true;
    }

    @Override
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
        if (move.animation().equals("bash")) sound(SHIELD, 1.6f, 0.6f);
    }

    // -- Behind his shield

    private boolean isGuarding() {
        return isAttacking() && tickCount - guarded <= 1;
    }

    /** Whether his shield is between him and that place. */
    private boolean isCovered(double x, double z) {
        return StrixPorcelainMoves.isCovered(facing(), x - getX(), z - getZ());
    }

    @Override
    @Nullable String advice() {
        return isGuarding() && opponent() != null && isCovered(opponent().getX(), opponent().getZ()) ? "aether.strix.games.behind" : super.advice();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        Entity attacker = source.getEntity();
        if (attacker == null || !isGuarding()) return super.hurtServer(level, source, amount, type);
        if (isCovered(attacker.getX(), attacker.getZ())) {
            bounce(attacker);
            return false;
        }
        fromBehind = true;
        try {
            return super.hurtServer(level, source, amount, type);
        } finally {
            fromBehind = false;
        }
    }

    private void bounce(Entity attacker) {
        if (tickCount - bouncedAt < BOUNCE_GAP) return;
        bouncedAt = tickCount;
        sound(SHIELD, 1.6f, 1.2f);
        sound(CHIME, 1.4f, 1.6f);
        Location shield = getBukkitEntity().getLocation();
        Vector way = new Vector(attacker.getX() - getX(), 0, attacker.getZ() - getZ());
        if (way.lengthSquared() > 1e-6) shield.add(way.normalize().multiply(SHIELD_AHEAD));
        shield.add(0, getBbHeight() / 2, 0);
        PlainParticles.show(getBukkitLivingEntity(), shield, viewer -> viewer.spawnParticle(Particle.ELECTRIC_SPARK, shield, 14, 0.2, 0.4, 0.2, 0.25));
        SkillModel.scatter(SkillLook.painted(getBukkitLivingEntity()), shield, null, "swordstorm", "shard", 5, 1.2, 1, 0.5f, 7);
    }

    @Override
    public void damageBreakbar(double amount) {
        super.damageBreakbar(fromBehind ? amount * EXPOSED : amount);
    }

    /** Skills that only control him bounce off as well. */
    @Override
    protected boolean canBeBroken() {
        return !isGuarding() || opponent() != null && !isCovered(opponent().getX(), opponent().getZ());
    }
}
