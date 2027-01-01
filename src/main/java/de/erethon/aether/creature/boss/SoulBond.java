package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.CryptSettings;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** A band between Skarul and one player: after a warning, that player takes the damage that he takes. */
final class SoulBond {

    static final int WARNING = 20;
    private static final int PAYS_EVERY = 10;
    private static final double LOOSE = 0.8;

    /** Damage that waits to be dealt, with a limit on how much of it comes through. */
    static final class Debt {
        private double collected;
        /** What the last payment took. */
        private double paid;

        void add(double damage) {
            if (damage > 0) collected += damage;
        }

        /**
         * To be called twice a second. Two payments in a row never take more than the limit, and what is above it is gone.
         *
         * @param most the most in one second
         */
        double pay(double most) {
            paid = Math.clamp(collected, 0, Math.max(0, most - paid));
            collected = 0;
            return paid;
        }
    }

    private final ActionBoss boss;
    private final CryptSettings settings;
    private final Tether tether = Tether.magic();
    private Debt debt = new Debt();
    private @Nullable Player bound;
    /** Ticks since it was cast. */
    private int age;

    SoulBond(@NotNull ActionBoss boss, @NotNull CryptSettings settings) {
        this.boss = boss;
        this.settings = settings;
    }

    void cast(@NotNull List<Player> players) {
        if (players.isEmpty()) return;
        bound = players.get(ThreadLocalRandom.current().nextInt(players.size()));
        debt = new Debt();
        age = 0;
    }

    /** The boss has lost that much. */
    void takes(double damage) {
        if (bound != null && !isWarning()) debt.add(damage * settings.bondShare());
    }

    /** @return whoever is at the other end, or null */
    @Nullable Player bound() {
        return bound;
    }

    boolean isWarning() {
        return age < WARNING;
    }

    /** @return the share of the warning or of the band that is left */
    double share() {
        return isWarning() ? 1 - (double) age / WARNING : 1 - (double) (age - WARNING) / settings.bondTicks();
    }

    /** To be called every tick. */
    void tick(@NotNull Collection<Player> players, @NotNull Location chest) {
        tether.tick();
        if (bound == null) return;
        if (!players.contains(bound) || bound.isDead()) {
            tear();
            return;
        }
        age++;
        boolean over = age >= WARNING + settings.bondTicks();
        tether.hold(chest, bound.getLocation().add(0, 1.2, 0), isWarning() ? LOOSE : 0, !isWarning());
        if (!isWarning() && (over || (age - WARNING) % PAYS_EVERY == 0)) pay();
        if (over) tear();
    }

    private void pay() {
        var health = bound.getAttribute(Attribute.MAX_HEALTH);
        if (health != null) boss.enchantBy(bound, "bond", debt.pay(health.getValue() * settings.bondMost()));
    }

    void tear() {
        tether.snap();
        bound = null;
    }

    void clear() {
        tether.close();
        bound = null;
    }
}
