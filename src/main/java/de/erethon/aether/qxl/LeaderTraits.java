package de.erethon.aether.qxl;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.spawning.EncounterSpawnPlacement;
import de.erethon.questsxl.livingworld.QEvent;
import de.erethon.questsxl.runtime.RuntimeScope;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.event.entity.EntityTargetEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/** What a single strong mob of an event does once it is hurt. */
public final class LeaderTraits {

    public static final String CALLS_ARCHERS = "calls_archers";
    public static final String FLEES_ONCE = "flees_once";
    /** These only change numbers, which the recipe passes on by itself. */
    private static final Set<String> KNOWN = Set.of("none", "armored", "brutal", "swift", CALLS_ARCHERS, FLEES_ONCE);

    private static final double CALL_BELOW = 0.6;
    private static final double FLEE_BELOW = 0.35;
    private static final float HEAL = 0.25f;
    private static final int HELPERS = 2;
    private static final int FLEE_TICKS = 100;
    private static final int CHECK_TICKS = 5;

    private LeaderTraits() {
    }

    public static void requireKnown(Collection<String> traits) {
        for (String trait : traits) {
            if (!KNOWN.contains(trait)) throw new IllegalArgumentException("Unknown trait " + trait + ". Known: " + String.join(", ", KNOWN.stream().sorted().toList()));
        }
    }

    /** Watches a mob for as long as its stage runs. */
    public static void watch(RuntimeScope scope, QEvent event, AetherBaseMob mob, Collection<String> traits, @Nullable NPCData helper, int level) {
        boolean calls = traits.contains(CALLS_ARCHERS) && helper != null;
        boolean flees = traits.contains(FLEES_ONCE);
        if (!calls && !flees) return;
        scope.repeating(watch(mob, flees, calls ? () -> call(event, mob, helper, level) : null), CHECK_TICKS, CHECK_TICKS);
    }

    /** @return what has to run regularly to notice that the mob is hurt */
    public static Runnable watch(AetherBaseMob mob, boolean flees, @Nullable Runnable call) {
        FleeOnce flee = new FleeOnce(mob);
        if (flees) mob.getGoalSelector().addGoal(-4, flee);
        boolean[] called = {call == null};
        return () -> {
            if (!mob.isAlive()) return;
            float health = mob.getHealth() / mob.getMaxHealth();
            if (!called[0] && health <= CALL_BELOW) {
                called[0] = true;
                mob.level().getWorld().playSound(mob.getBukkitEntity().getLocation(), Sound.EVENT_RAID_HORN, 32, 1);
                call.run();
            }
            if (flees && !flee.used && health <= FLEE_BELOW) flee.begin();
        };
    }

    private static void call(QEvent event, AetherBaseMob mob, NPCData helper, int level) {
        Location center = mob.getBukkitEntity().getLocation();
        for (int i = 0; i < HELPERS; i++) {
            double angle = Math.random() * Math.PI * 2;
            Location point = center.clone().add(Math.cos(angle) * 6, 0, Math.sin(angle) * 6);
            try {
                AetherBaseMob spawned = QxlMobSpawner.create(helper, point, level);
                Location place = EncounterSpawnPlacement.findEventPosition((ServerLevel) spawned.level(), spawned, point);
                if (place == null) {
                    spawned.discard();
                    continue;
                }
                spawned.snapTo(place.getX(), place.getY(), place.getZ(), place.getYaw(), place.getPitch());
                QxlMobSpawner.addEventMob(spawned, event);
                QxlMobSpawner.setDefaultEventHome(spawned, event);
                if (mob.getTarget() != null) spawned.setCombatTarget(mob.getTarget(), EntityTargetEvent.TargetReason.REINFORCEMENT_TARGET);
            } catch (ReflectiveOperationException | RuntimeException e) {
                event.getTrace().add("error", "No reinforcement: " + e.getMessage());
            }
        }
    }

    /** Runs away for a moment and catches its breath, but stays at the place. */
    private static final class FleeOnce extends Goal {
        private final AetherBaseMob mob;
        private boolean used;
        private int until;

        private FleeOnce(AetherBaseMob mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        private void begin() {
            used = true;
            until = mob.tickCount + FLEE_TICKS;
        }

        @Override
        public boolean canUse() {
            return mob.tickCount < until;
        }

        @Override
        public void start() {
            mob.setAggressive(false);
            run();
        }

        @Override
        public void tick() {
            if (mob.getNavigation().isDone()) run();
        }

        private void run() {
            LivingEntity from = mob.getTarget() != null ? mob.getTarget() : mob.getLastHurtByMob();
            Vec3 away = from == null ? DefaultRandomPos.getPos(mob, 14, 5) : DefaultRandomPos.getPosAway(mob, 14, 5, from.position());
            if (away != null && (!mob.hasDefaultEventHome() || mob.isInEventArea(away))) mob.getNavigation().moveTo(away.x, away.y, away.z, 1.5);
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
            if (mob.isAlive()) mob.setHealth(Math.min(mob.getMaxHealth(), mob.getHealth() + mob.getMaxHealth() * HEAL));
        }
    }
}
