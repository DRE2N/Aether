package de.erethon.aether.events;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.EntityEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** Something in the fight of a boss that statistics want to know. It has already happened, and nothing changes it. */
public class BossMomentEvent extends EntityEvent {

    public enum Kind {
        /** Somebody has begun to fight it. */
        START,
        /** Another part of the fight begins. */
        PHASE,
        /** Its posture is broken. */
        KNEELS,
        /** A scene that can be stopped is over: STOPPED, COMPLETED, or CUT if another part of the fight came first. */
        SCENE,
        /** A creature that belongs to its fight is no more: KILLED, or GONE if nobody killed it. */
        HELPER,
        /** The fight is over: DEFEATED, RESET because everybody left, or REMOVED by whoever runs it, as a dungeon does after a lost fight. */
        END
    }

    /**
     * @param name    animation of the scene or id of the creature
     * @param seconds how long the scene, the creature or the fight lasted, and for the rest the time since the fight began
     * @param damage  share of what it takes to stop a scene that came from damage
     * @param control the same for control skills
     */
    public record Moment(@NotNull Kind kind, @Nullable String name, @Nullable String outcome, double seconds, double damage, double control) {
    }

    private static final HandlerList handlers = new HandlerList();

    private final UUID fight;
    private final int phase;
    private final double health;
    private final List<Player> players;
    private final Moment moment;

    /**
     * @param fight   the same for everything that belongs to one try
     * @param phase   counted from 0
     * @param health  share of its health that is left
     * @param players who fights it, or who did last
     */
    public BossMomentEvent(@NotNull LivingEntity boss, @NotNull UUID fight, int phase, double health, @NotNull List<Player> players, @NotNull Moment moment) {
        super(boss);
        this.fight = fight;
        this.phase = phase;
        this.health = health;
        this.players = List.copyOf(players);
        this.moment = moment;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    @Override
    public @NotNull LivingEntity getEntity() {
        return (LivingEntity) super.getEntity();
    }

    public @NotNull UUID getFight() {
        return fight;
    }

    public int getPhase() {
        return phase;
    }

    public double getHealth() {
        return health;
    }

    public @NotNull List<Player> getPlayers() {
        return players;
    }

    public @NotNull Moment getMoment() {
        return moment;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return handlers;
    }
}
