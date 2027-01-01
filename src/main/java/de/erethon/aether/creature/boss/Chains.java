package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.aether.combat.CryptSettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Chains from the necromancer to the players. Whatever hurts one of them hurts all the others on a chain as well. */
final class Chains implements Listener {

    private static final int PAYS_EVERY = 10;
    private static final double SLACK = 0.25;

    private final ActionBoss boss;
    private final CryptSettings settings;
    private final Map<UUID, Tether> chains = new HashMap<>();
    /** Damage that has not been dealt yet. */
    private final Map<UUID, Double> owed = new HashMap<>();
    private final List<Tether> torn = new ArrayList<>();
    private int left;
    /** Whoever the chains are hurting right now. */
    private @Nullable UUID paying;

    Chains(@NotNull ActionBoss boss, @NotNull CryptSettings settings) {
        this.boss = boss;
        this.settings = settings;
        Bukkit.getPluginManager().registerEvents(this, Aether.getInstance());
    }

    void cast(@NotNull Collection<Player> players) {
        clear();
        left = settings.chainTicks();
        for (Player player : players) chains.put(player.getUniqueId(), Tether.magic());
    }

    boolean isHeld() {
        return !chains.isEmpty();
    }

    /** @return the share of the time that is left */
    double share() {
        return (double) left / settings.chainTicks();
    }

    /**
     * To be called every tick.
     *
     * @param chest where all chains begin
     */
    void tick(@NotNull Collection<Player> players, @NotNull Location chest) {
        torn.forEach(Tether::tick);
        torn.removeIf(Tether::isGone);
        if (chains.isEmpty()) return;
        // Whoever falls loses their chain.
        for (UUID id : List.copyOf(chains.keySet())) {
            if (players.stream().anyMatch(player -> player.getUniqueId().equals(id) && !player.isDead())) continue;
            tear(id);
            owed.remove(id);
        }
        boolean over = --left <= 0;
        for (Player player : players) {
            Tether chain = chains.get(player.getUniqueId());
            if (chain == null) continue;
            chain.hold(chest, player.getLocation().add(0, 1.2, 0), SLACK, false);
            chain.tick();
        }
        if (over || left % PAYS_EVERY == 0) pay(players);
        if (over) List.copyOf(chains.keySet()).forEach(this::tear);
    }

    private void pay(Collection<Player> players) {
        for (Player player : players) {
            Double amount = owed.remove(player.getUniqueId());
            if (amount == null || !chains.containsKey(player.getUniqueId())) continue;
            paying = player.getUniqueId();
            try {
                boss.enchantBy(player, "chains", within(amount, player.getHealth()));
            } finally {
                paying = null;
            }
        }
    }

    private void tear(UUID id) {
        Tether chain = chains.remove(id);
        if (chain == null) return;
        chain.snap();
        torn.add(chain);
    }

    /** Resistances and effects must not turn what the chains deal into more than somebody can take. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPayment(EntityDamageEvent event) {
        if (paying != null && event.getEntity() instanceof Player player && player.getUniqueId().equals(paying)) {
            event.setDamage(within(event.getDamage(), player.getHealth()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (paying != null || chains.isEmpty() || !(event.getEntity() instanceof Player player)) return;
        spread(owed, chains.keySet(), player.getUniqueId(), Math.min(event.getFinalDamage(), player.getHealth()), settings.chainShare());
    }

    /** Adds to what the other chained players owe when one of them is hurt. */
    static void spread(Map<UUID, Double> owed, Collection<UUID> chained, UUID hurt, double damage, double share) {
        if (!chained.contains(hurt) || damage <= 0) return;
        for (UUID other : chained) if (!other.equals(hurt)) owed.merge(other, damage * share, Double::sum);
    }

    /** @return what the chains may take, as they leave everybody at least 1 health */
    static double within(double amount, double health) {
        return Math.clamp(amount, 0, Math.max(0, health - 1));
    }

    void clear() {
        chains.values().forEach(Tether::close);
        chains.clear();
        torn.forEach(Tether::close);
        torn.clear();
        owed.clear();
    }

    void close() {
        clear();
        HandlerList.unregisterAll(this);
    }
}
