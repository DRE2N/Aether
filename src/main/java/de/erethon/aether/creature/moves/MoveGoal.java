package de.erethon.aether.creature.moves;

import de.erethon.aether.ai.tactics.Cues;
import de.erethon.aether.ai.tactics.Tactician;
import de.erethon.aether.creature.PlayerCombatTracker;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Chooses one of the {@link Move}s from time to time and goes through it. The area is shown before. */
public abstract class MoveGoal<T extends MovesetMob, M extends Move> extends Goal {

    private static final int CHECK_TICKS = 5;

    protected final T mob;
    private final List<M> moves;
    private final int pause;
    private final Map<M, Integer> rested = new HashMap<>();
    private @Nullable M move;
    private @Nullable Telegraph area;
    private int tick;
    private int nextCheck;
    private int nextMove;
    private boolean inFight;
    private boolean interrupted;
    /** Ticks until it has caught itself, or 0 if nothing has thrown it. */
    private int staggers;

    /** @param pause ticks between two moves, at least */
    protected MoveGoal(T mob, int pause, List<M> moves) {
        this.mob = mob;
        this.pause = pause;
        this.moves = moves;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    protected abstract int staggerTicks();

    protected abstract void soundStagger();

    /** Whether it makes sense to do that now. */
    protected abstract boolean fits(M candidate, LivingEntity target, double distance);

    /** @return ticks until somebody can be hurt, or 0 if nobody has to watch it */
    protected abstract int warning(M chosen, LivingEntity target);

    /** @return the area that is in danger */
    protected abstract @Nullable Telegraph begin(M chosen, LivingEntity target);

    /** To be called every tick, beginning with 0. */
    protected abstract void act(M current, int tick, @Nullable LivingEntity target, @Nullable Telegraph area);

    /** Something has thrown it, or it is dead. */
    protected abstract void breakOff(M current);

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
        double distance = mob.distanceOnGround(target) / mob.size();
        List<M> possible = new ArrayList<>();
        for (M candidate : moves) {
            // Those that keep somebody away do not wait for the others.
            if (mob.tickCount < nextMove && !candidate.isUrgent() || mob.tickCount < rested.getOrDefault(candidate, 0)) continue;
            if (fits(candidate, target, distance)) possible.add(candidate);
        }
        if (possible.isEmpty()) return false;
        M chosen = possible.stream().filter(Move::isUrgent).findFirst().orElseGet(() -> possible.get(mob.getRandom().nextInt(possible.size())));
        if (!reserve(warning(chosen, target), target)) return false;
        move = chosen;
        return true;
    }

    /** Nobody has to watch two warnings at once, unless they belong to an encounter that was made for that. */
    private boolean reserve(int warning, LivingEntity target) {
        return warning <= 0 || mob.isEncounterMob() || !(target instanceof Player player)
                || PlayerCombatTracker.getInstance().tryBeginWindup(player.getUUID(), mob.getUUID(), warning);
    }

    /** Whether it does that right now, and nothing has thrown it out of it. */
    protected final boolean isDoing(M candidate) {
        return move == candidate && staggers == 0;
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
        LivingEntity target = mob.getTarget();
        if (move == null || target == null) {
            move = null;
            return;
        }
        tick = 0;
        interrupted = false;
        staggers = 0;
        rested.put(move, mob.tickCount + move.rest());
        mob.getNavigation().stop();
        mob.play(move.animation(), 2);
        area = begin(move, target);
        Cues.flash(mob);
    }

    @Override
    public void stop() {
        move = null;
        closeArea();
        nextMove = mob.tickCount + pause + mob.getRandom().nextInt(pause);
        PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
    }

    /** It is dead or gone. */
    void abort() {
        if (move == null) return;
        if (staggers == 0) breakOff(move);
        stop();
    }

    void onHurt(double damage) {
        if (move != null && staggers == 0 && tick < move.interruptibleUntil() && damage >= mob.getMaxHealth() * move.heavyBlow()) interrupted = true;
    }

    @Override
    public void tick() {
        if (move == null) return;
        if (staggers > 0) {
            if (--staggers == 0) move = null;
            return;
        }
        if (interrupted || Tactician.isStunned(mob)) {
            stagger();
            return;
        }
        act(move, tick, mob.getTarget(), area);
        if (tick == move.actsAt()) PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
        if (++tick >= move.ticks()) move = null;
    }

    private void stagger() {
        interrupted = false;
        staggers = staggerTicks();
        breakOff(move);
        closeArea();
        PlayerCombatTracker.getInstance().releaseWindup(mob.getUUID());
        mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
        mob.play("stagger", 1);
        soundStagger();
    }

    private void closeArea() {
        if (area != null) area.close();
        area = null;
    }

    /** Leaves the area to something that goes on without the mob. */
    protected void releaseArea() {
        area = null;
    }
}
