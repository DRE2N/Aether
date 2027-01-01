package de.erethon.aether.creature.boss;

import de.erethon.aether.events.BossMomentEvent;
import de.erethon.aether.events.BossMomentEvent.Kind;
import de.erethon.aether.events.BossMomentEvent.Moment;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Tells everybody who listens what happens in the fight of a boss, see {@link BossMomentEvent}. It changes nothing in it. */
final class Chronicle {

    private static final double TICKS = 20;

    private record Helper(LivingEntity mob, String name, int since) {
    }

    /** A scene that can be stopped, with how much damage and control have done for that. */
    private static final class Scene {
        private final String name;
        private final int since;
        private final int phase;
        private double damage;
        private double control;

        private Scene(String name, int since, int phase) {
            this.name = name;
            this.since = since;
            this.phase = phase;
        }
    }

    private final ActionBoss boss;
    private final List<Helper> helpers = new ArrayList<>();
    private List<Player> fighters = List.of();
    private @Nullable UUID fight;
    private int since;
    private @Nullable Scene scene;

    Chronicle(@NotNull ActionBoss boss) {
        this.boss = boss;
    }

    /** To be called every tick while somebody fights it. */
    void tick(@NotNull List<Player> fighters) {
        this.fighters = fighters;
        if (fight == null) {
            fight = UUID.randomUUID();
            since = boss.tickCount;
            tell(Kind.START, null, null);
        }
        helpers.removeIf(this::isGone);
    }

    void phase() {
        tell(Kind.PHASE, null, null);
    }

    void kneels() {
        tell(Kind.KNEELS, null, null);
    }

    void helper(@NotNull LivingEntity mob, @NotNull String name) {
        helpers.add(new Helper(mob, name, boss.tickCount));
    }

    private boolean isGone(Helper helper) {
        boolean killed = helper.mob.isDeadOrDying();
        if (!killed && !helper.mob.isRemoved()) return false;
        tell(helper, killed);
        return true;
    }

    private void tell(Helper helper, boolean killed) {
        tell(new Moment(Kind.HELPER, helper.name, killed ? "KILLED" : "GONE", seconds(helper.since), 0, 0));
    }

    void sceneBegins(@NotNull String name) {
        scene = new Scene(name, boss.tickCount, boss.getCurrentPhase());
    }

    void damaged(double part) {
        if (scene != null) scene.damage += part;
    }

    void controlled(double part) {
        if (scene != null) scene.control += part;
    }

    void sceneStopped() {
        endScene("STOPPED");
    }

    /** Nothing can stop it any more, if it has not been stopped before. */
    void sceneCompleted() {
        if (scene != null) endScene(scene.phase == boss.getCurrentPhase() ? "COMPLETED" : "CUT");
    }

    private void endScene(String outcome) {
        if (scene == null) return;
        Scene over = scene;
        scene = null;
        tell(new Moment(Kind.SCENE, over.name, outcome, seconds(over.since), over.damage, over.control));
    }

    /** The fight is over. Calling it again does nothing. */
    void end(@NotNull String outcome) {
        endScene("CUT");
        helpers.forEach(helper -> tell(helper, helper.mob.isDeadOrDying()));
        helpers.clear();
        tell(Kind.END, null, outcome);
        fight = null;
    }

    private double seconds(int since) {
        return (boss.tickCount - since) / TICKS;
    }

    private void tell(Kind kind, @Nullable String name, @Nullable String outcome) {
        tell(new Moment(kind, name, outcome, seconds(since), 0, 0));
    }

    private void tell(Moment moment) {
        if (fight == null) return;
        new BossMomentEvent(boss.getBukkitLivingEntity(), fight, boss.getCurrentPhase(), boss.getHealth() / boss.getMaxHealth(), fighters, moment).callEvent();
    }
}
