package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import de.erethon.papyrus.CraftPDamageType;
import net.kyori.adventure.key.Key;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/**
 * A porcelain gladiator. In a duel there is only one player for it: nobody else is hurt by it, can hurt it or sees where
 * its blows land. It never reaches farther than eight blocks, so that it cannot hit over the walls of its part of the
 * arena. Without a duel it fights whoever is there.
 */
public abstract class StrixPorcelainGladiator extends StrixPorcelain {

    private static final Key SAND = Key.key("block.sand.break");

    static final int SPAWN_TICKS = 30;
    static final int SHATTERS_AT = 26;
    /** One player has to break it alone. */
    private static final double POSTURE = 0.3;
    /** Whoever comes next is not attacked at once. */
    private static final int BREATHER = 20;

    private boolean dueling;
    private @Nullable Player opponent;
    /** Until then it cannot defend itself. */
    private int openUntil;

    protected StrixPorcelainGladiator(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    protected StrixPorcelainGladiator(NPCData data, World world, Integer overrideLevel, BossForm form) {
        super(data, world, overrideLevel, form);
        postureShare = POSTURE;
        chainChance = StrixPorcelainMoves.SECOND_ATTACK;
        // With several duels at once nobody could tell whose bar is whose. Its health floats above it.
        hideBossBar();
    }

    @Override
    protected boolean hasNameplate() {
        return true;
    }

    /** Its shards hurt nobody. Whoever has won alone has earned that. */
    @Override
    int shattersAt() {
        return SHATTERS_AT;
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        playScene("spawn", SPAWN_TICKS, 0);
        strikePose();
        sound(SAND, 2, 0.6f);
        sound(CRACK, 1.5f, 0.6f);
    }

    // -- The duel

    /** What its opponent should do right now, as the key of a text, or null if there is nothing special. */
    @Nullable String advice() {
        return isAttacking() && tickCount < openUntil ? "aether.strix.games.open" : null;
    }

    /** It cannot defend itself for that long, and its opponent reads that. */
    final void lieOpen(int ticks) {
        openUntil = tickCount + ticks;
    }

    /**
     * From now on it fights only this player.
     *
     * @param opponent null to wait at its place, where nobody can hurt it, see {@link #opponent}
     * @param damage   multiplies the damage of all of its attacks
     */
    void duel(@Nullable Player opponent, double damage) {
        dueling = true;
        opponent(opponent);
        host(() -> isThere(this.opponent) ? List.of(this.opponent) : List.of(), damage);
    }

    /** Somebody else takes over the duel, with the health it has left. Nobody for null. */
    void opponent(@Nullable Player next) {
        if (next == opponent) return;
        onOpponentGone();
        opponent = next;
    }

    @Nullable Player opponent() {
        return opponent;
    }

    /** The duel is over, and it fights all of them. */
    void release(@NotNull Supplier<? extends Collection<Player>> players, double damage) {
        opponent(null);
        dueling = false;
        host(players, damage);
    }

    /** Whether somebody has defeated it. It still stands there for a moment until it shatters. */
    boolean beaten() {
        return isDeadOrDying() || isRemoved();
    }

    /** What it was doing to its opponent ends. */
    void onOpponentGone() {
        if (beaten()) return;
        if (isAttacking()) gesture("idle", 6);
        holdBack(BREATHER);
    }

    private static boolean isThere(@Nullable Player player) {
        return player != null && player.isValid() && !player.isDead();
    }

    @Override
    protected boolean showsMarksTo(Player player) {
        return !dueling || player.equals(opponent);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        if (dueling && source.getEntity() instanceof ServerPlayer player && !player.getBukkitEntity().equals(opponent)) return false;
        return super.hurtServer(level, source, amount, type);
    }
}
