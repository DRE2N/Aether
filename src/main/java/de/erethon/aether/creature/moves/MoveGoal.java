package de.erethon.aether.creature.moves;

import de.erethon.aether.Aether;
import de.erethon.aether.ai.behavior.AetherAction;
import de.erethon.aether.ai.behavior.BehaviorContext;
import de.erethon.aether.ai.behavior.actions.EnrageAction;
import de.erethon.aether.ai.tactics.Cues;
import de.erethon.aether.ai.tactics.Tactician;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.ModelledMob;
import de.erethon.aether.creature.PlayerCombatTracker;
import de.erethon.spellbook.api.SpellData;
import de.erethon.spellbook.api.SpellbookAPI;
import de.erethon.spellbook.spells.SpellbookBaseSpell;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Chooses one of the {@link Move}s from time to time and goes through it. What it does to others is up to its spell. */
public final class MoveGoal extends Goal {

    private static final int CHECK_TICKS = 5;
    /** Degrees per tick. */
    private static final float TURNING = 14;

    private final AetherBaseMob mob;
    private final List<Move> moves;
    /** Ticks between two moves, at least. */
    private final int pause;
    private final int staggerTicks;
    private final BehaviorContext context;
    private final Map<Move, Integer> rested = new HashMap<>();
    private @Nullable Move move;
    private @Nullable SpellbookBaseSpell spell;
    private int actsAt;
    private int aimsUntil;
    private int tick;
    private int nextCheck;
    private int nextMove;
    private boolean inFight;
    private boolean interrupted;
    /** Ticks until it has caught itself, or 0 if nothing has thrown it. */
    private int staggers;

    public MoveGoal(@NotNull AetherBaseMob mob) {
        this.mob = mob;
        ConfigurationSection config = mob.getData().getCfg();
        moves = mob.getData().getMoves();
        pause = Math.max(1, config.getInt(Move.PAUSE, Move.USUAL_PAUSE));
        staggerTicks = Math.max(1, config.getInt(Move.STAGGER, Move.USUAL_STAGGER));
        // Larger mobs also reach farther.
        context = new BehaviorContext(null, mob) {
            @Override
            public double distanceTo(LivingEntity other) {
                return mob.distanceOnGround(other) / mob.size();
            }
        };
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        if (mob.tickCount < nextCheck) return false;
        nextCheck = mob.tickCount + CHECK_TICKS;
        LivingEntity target = mob.getTarget();
        if (target == null) {
            inFight = false;
            return false;
        }
        if (!inFight) {
            inFight = true;
            nextMove = mob.tickCount + mob.getRandom().nextInt(pause);
        }
        if (!mob.onGround() || Tactician.isStunned(mob) || !mob.getSensing().hasLineOfSight(target)) return false;
        List<Move> possible = new ArrayList<>();
        for (Move candidate : moves) {
            // Those that keep somebody away do not wait for the others.
            if (mob.tickCount < nextMove && !candidate.isUrgent() || mob.tickCount < rested.getOrDefault(candidate, 0)) continue;
            if (candidate.conditions().stream().allMatch(condition -> condition.check(context))) possible.add(candidate);
        }
        if (possible.isEmpty()) return false;
        Move chosen = possible.stream().filter(Move::isUrgent).findFirst().orElseGet(() -> possible.get(mob.getRandom().nextInt(possible.size())));
        SpellData data = data(chosen);
        if (chosen.spell() != null && data == null) {
            Aether.addException(mob.getData().getID(), "Unknown spell in " + Move.PATH + "." + chosen.id() + ": " + chosen.spell(), "Use a valid Spellbook spell ID", null);
            rested.put(chosen, Integer.MAX_VALUE);
            return false;
        }
        int acts = chosen.actsAt() != Move.BY_SPELL ? chosen.actsAt() : data.getInt("castTicks", 0);
        // Nobody has to watch out for something that only helps its own side.
        if (data != null && !reserve(acts, target)) return false;
        move = chosen;
        actsAt = acts;
        aimsUntil = data == null ? acts / 2 : data.getInt("aimTicks", acts / 2);
        return true;
    }

    private static @Nullable SpellData data(Move move) {
        return move.spell() == null ? null : SpellbookAPI.getInstance().getLibrary().getSpellByID(move.spell());
    }

    /** Nobody has to watch two warnings at once, unless they belong to an encounter that was made for that. */
    private boolean reserve(int warning, LivingEntity target) {
        return warning <= 0 || mob.isEncounterMob() || !(target instanceof Player player)
                || PlayerCombatTracker.getInstance().tryBeginWindup(player.getUUID(), mob.getUUID(), warning);
    }

    /** Whether it is about to make others furious. */
    public boolean isCalling() {
        return move != null && staggers == 0 && move.actions().stream().anyMatch(EnrageAction.class::isInstance);
    }

    @Override
    public boolean canContinueToUse() {
        return move != null;
    }

    @Override
    public boolean isInterruptable() {
        return false;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        if (move == null || mob.getTarget() == null) {
            move = null;
            return;
        }
        tick = 0;
        interrupted = false;
        staggers = 0;
        rested.put(move, mob.tickCount + move.rest());
        mob.getNavigation().stop();
        if (move.animation() != null) play(move.animation(), 2);
        SpellData data = data(move);
        spell = data != null && data.queue(mob.getBukkitLivingEntity()) instanceof SpellbookBaseSpell cast ? cast : null;
        Cues.flash(mob);
        mob.getTactics().setAction(move.id());
    }

    private void play(String animation, int fade) {
        if (mob instanceof ModelledMob modelled) modelled.play(animation, fade);
    }

    @Override
    public void stop() {
        move = null;
        stopSpell();
        mob.getTactics().setAction(null);
        nextMove = mob.tickCount + pause + mob.getRandom().nextInt(pause);
        PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
    }

    /** What it has already thrown goes on without it. */
    private void stopSpell() {
        if (spell != null && spell.isActing()) spell.interrupt();
        spell = null;
    }

    /** It is dead or gone. */
    public void abort() {
        if (move != null) stop();
    }

    public void onHurt(double damage) {
        if (move == null || staggers > 0 || !move.interrupt().isEnough(damage / mob.getMaxHealth())) return;
        boolean stoppable = move.interruptibleUntil() != Move.BY_SPELL ? tick < move.interruptibleUntil() : tick < actsAt || spell != null && spell.isActing();
        if (stoppable) interrupted = true;
    }

    @Override
    public void tick() {
        if (move == null) return;
        if (staggers > 0) {
            if (--staggers == 0) move = null;
            return;
        }
        if (interrupted || Tactician.isStunned(mob) || spell != null && spell.isInterrupted()) {
            stagger();
            return;
        }
        LivingEntity target = mob.getTarget();
        if (target != null && tick < aimsUntil) turnTo(target);
        if (tick == actsAt) {
            PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
            for (AetherAction action : move.actions()) action.execute(context);
        }
        if (++tick >= move.ticks()) move = null;
    }

    private void stagger() {
        interrupted = false;
        staggers = staggerTicks;
        stopSpell();
        PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
        mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
        mob.getTactics().setAction(move.id() + " staggers");
        play("stagger", 1);
        mob.soundStagger();
    }

    private void turnTo(LivingEntity target) {
        float wanted = (float) Math.toDegrees(Math.atan2(mob.getX() - target.getX(), target.getZ() - mob.getZ()));
        float yaw = Mth.approachDegrees(mob.getYRot(), wanted, TURNING);
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
    }
}
