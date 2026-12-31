package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import de.erethon.spellbook.api.EffectData;
import net.kyori.adventure.key.Key;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

import static de.erethon.aether.creature.boss.StrixPorcelainMoves.*;

/**
 * The gladiator with trident and net. The net holds whoever is below it, and the long thrust follows, but not before
 * they are free again. If it catches nobody, he has to haul it in. He also throws his trident at whoever is far away and
 * stands there without it for a moment, and whirls the net around him, over the head of whoever is close.
 */
public class StrixRetiarius extends StrixPorcelainGladiator {

    private static final Key NET_THROWN = Key.key("item.trident.throw");
    private static final Key NET_LANDS = Key.key("block.chain.place");
    private static final Key NET_WHIRS = Key.key("entity.breeze.idle_air");
    private static final Key TRIDENT_THROWN = Key.key("item.trident.riptide_1");
    private static final Key TRIDENT_STICKS = Key.key("item.trident.hit_ground");
    private static final int HAUL_GAP = 8;
    private static final int WHIRL_GAP = 7;
    private static final String HOLD = "Stun";

    /** How far he steps in a tick to where the net will meet his target, for a model of the normal size. */
    private static final double NET_STEP = 0.1;

    /** In blocks, for the size he has in the game. */
    private static final EntityDimensions BODY = EntityDimensions.scalable(1.4f, 3);

    private List<Player> fighters = List.of();
    private @Nullable Player caught;

    protected StrixRetiarius(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public StrixRetiarius(NPCData data, World world) {
        this(data, world, null);
    }

    public StrixRetiarius(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, RETIARIUS);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return BODY;
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        this.fighters = fighters;
        super.onFight(fighters);
    }

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        // What follows a throw depends on whether the net catches somebody.
        if (frame == 0) chainChance = move.animation().equals("net") ? 0 : SECOND_ATTACK;
        switch (move.animation()) {
            case "net" -> throwNet(frame);
            case "hurl" -> {
                if (frame == HURL_AT) sound(TRIDENT_THROWN, 1.8f, 0.7f);
                if (frame == HURL_HAULS) {
                    sound(TRIDENT_STICKS, 1.8f, 0.7f);
                    lieOpen(HURL_ARMED - HURL_HAULS);
                }
                if (frame > HURL_HAULS && frame < HURL_ARMED && frame % HAUL_GAP == 0) sound(NET_LANDS, 1.2f, 0.8f);
            }
            case "whirl" -> {
                if (frame < NET_WHIRLS && frame % WHIRL_GAP == 0) sound(NET_WHIRS, 1.2f, 0.6f + 0.02f * frame);
                if (frame == NET_WHIRLS) sound(NET_LANDS, 1.8f, 0.6f);
            }
            default -> { }
        }
    }

    private void throwNet(int frame) {
        if (frame == 0) caught = null;
        if (frame < NET_AIMS) keepDistance();
        if (frame == NET_AIMS) halt();
        if (frame == NET_THROWS) sound(NET_THROWN, 1.6f, 0.6f);
        if (frame == NET_AT) sound(NET_LANDS, 1.8f, 0.6f);
    }

    /** The mark on the ground goes with him. */
    private void keepDistance() {
        double gap = fighters.stream().filter(this::isInFront).mapToDouble(this::distance).boxed()
                .min(Comparator.comparingDouble(distance -> Math.abs(distance - NET_AHEAD))).map(distance -> distance - NET_AHEAD).orElse(0.0);
        Vector step = facing().multiply(Math.clamp(gap, -NET_STEP, NET_STEP) * size());
        setDeltaMovement(step.getX(), getDeltaMovement().y, step.getZ());
    }

    private boolean isInFront(Player player) {
        return player.getLocation().toVector().subtract(getBukkitEntity().getLocation().toVector()).setY(0).dot(facing()) > 0;
    }

    @Override
    protected void onHit(@NotNull BossMove move, @NotNull Player player) {
        if (!move.animation().equals("net")) return;
        EffectData hold = hold();
        // Skills cannot be used below the net, and a roll does nothing, but is not wasted either.
        if (hold != null) player.addEffect(getBukkitLivingEntity(), hold, HOLD_TICKS, 1);
        if (caught != null) return;
        caught = player;
        chainChance = 1;
        chase(player);
    }

    private static @Nullable EffectData hold() {
        return Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(HOLD);
    }

    private void letGo() {
        EffectData hold = hold();
        if (caught != null && hold != null && isHolding()) caught.removeEffect(hold);
        caught = null;
    }

    private boolean isHolding() {
        return caught.getEffects().stream().anyMatch(effect -> effect.data == hold() && getBukkitLivingEntity().equals(effect.getCaster()));
    }

    @Override
    void onOpponentGone() {
        super.onOpponentGone();
        letGo();
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (isDeadOrDying()) letGo();
    }

    @Override
    public void onRemoval(RemovalReason reason) {
        super.onRemoval(reason);
        letGo();
    }
}
