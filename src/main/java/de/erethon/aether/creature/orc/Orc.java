package de.erethon.aether.creature.orc;

import de.erethon.aether.creature.NPCData;
import de.erethon.aether.creature.moves.MovesetMob;
import de.erethon.papyrus.CraftPDamageType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.World;

/** A warrior of an orc tribe. What he can do depends on the modelId, see {@link OrcKind}. */
public class Orc extends MovesetMob {

    /** How far above or below him somebody can stand and still be hit. */
    private static final double REACH_HEIGHT = 2;
    /** A berserker with less than this share of his health gets furious, once. */
    private static final double RAGE_HEALTH = 0.4;
    private static final int RAGE_TICKS = 200;

    private final OrcKind kind;
    private int struckAt = -100;
    private boolean raged;

    protected Orc(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        kind = OrcKind.SHIELD;
    }

    public Orc(NPCData data, World world) {
        this(data, world, null);
    }

    public Orc(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
        kind = OrcKind.of(data.getCfg().getString("modelId"));
        fightWith(new OrcGoal(this, kind));
    }

    OrcKind kind() {
        return kind;
    }

    @Override
    public boolean isWithinMeleeAttackRange(LivingEntity target) {
        return distanceOnGround(target) <= kind.reach() * size() + target.getBbWidth() / 2 && Math.abs(target.getY() - getY()) <= REACH_HEIGHT * size();
    }

    /** The weapon comes down at the end of the windup. */
    @Override
    public void onAttackWindup() {
        struckAt = tickCount;
        play("attack", 2);
    }

    @Override
    public void playAttackAnimation() {
        // Usually it has already begun with the windup.
        if (tickCount - struckAt > kind.blowTicks()) onAttackWindup();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        boolean hurt = super.hurtServer(level, source, amount, type);
        if (hurt && kind == OrcKind.BERSERKER && !raged && isAlive() && getHealth() < getMaxHealth() * RAGE_HEALTH) {
            raged = true;
            getTactics().enrage(RAGE_TICKS);
        }
        return hurt;
    }
}
