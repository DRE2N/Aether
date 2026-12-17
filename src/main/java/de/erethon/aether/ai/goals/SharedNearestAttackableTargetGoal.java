package de.erethon.aether.ai.goals;

import de.erethon.aether.creature.AetherBaseMob;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Workers rank immutable candidates. Vanilla's targeting conditions and start event run on the tick thread. */
public final class SharedNearestAttackableTargetGoal<T extends LivingEntity> extends NearestAttackableTargetGoal<T> {
    private final AetherBaseMob owner;
    private final Class<T> type;
    private final int interval;
    private final Set<Integer> rejected = new HashSet<>();
    private CompletableFuture<int[]> pending;
    private int submitted;
    private int generation;
    private int nextSearch;
    private double originX, originY, originZ;
    private String scope;

    public SharedNearestAttackableTargetGoal(AetherBaseMob mob, Class<T> type, int interval, boolean mustSee) {
        super(mob, type, interval, mustSee, false, mob::testSpellbookTeam);
        this.owner = mob;
        this.type = type;
        this.interval = Math.max(1, this.randomInterval);
        nextSearch = MinecraftServer.currentTick + Math.floorMod(mob.getId(), this.interval);
    }

    @Override
    public boolean canUse() {
        int now = MinecraftServer.currentTick;
        double range = getFollowDistance();
        if (pending != null) {
            if (generation != CombatPerception.generation() || now - submitted > 6 || owner.distanceToSqr(originX, originY, originZ) > 16
                    || !java.util.Objects.equals(scope, owner.getInstanceScope())) {
                CombatPerception.expired();
                pending.cancel(false);
                pending = null;
                rejected.clear();
            } else if (!pending.isDone()) {
                return false;
            } else {
                int[] ids = pending.isCompletedExceptionally() ? null : pending.getNow(null);
                pending = null;
                ServerLevel level = getServerLevel(owner);
                if (ids != null) {
                    for (int id : ids) {
                        if (level.getEntity(id) instanceof LivingEntity candidate && type.isInstance(candidate)
                                && owner.distanceToSqr(candidate) <= range * range
                                && targetConditions.range(range).test(level, owner, candidate)) {
                            CombatPerception.applied();
                            target = candidate;
                            rejected.clear();
                            return true;
                        }
                        rejected.add(id);
                    }
                    if (ids.length < 8) rejected.clear();
                    else nextSearch = now;
                }
            }
        }
        if (now < nextSearch && !CombatPerception.hostileArrivedNear(owner, range)) return false;
        nextSearch = now + interval;
        generation = CombatPerception.generation();
        submitted = now;
        originX = owner.getX();
        originY = owner.getY();
        originZ = owner.getZ();
        scope = owner.getInstanceScope();
        pending = CombatPerception.request(owner, type, range, rejected);
        return false;
    }
}
