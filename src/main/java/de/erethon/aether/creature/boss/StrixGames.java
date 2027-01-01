package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.boss.StrixGamesPlan.Spot;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.Spellbook;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphManager;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import de.erethon.spellbook.spells.vfx.SkillLook;
import de.erethon.spellbook.spells.vfx.SkillModel;
import de.erethon.spellbook.spells.vfx.SkillVfx;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The trial of the arena. Walls divide it, and everybody duels a porcelain gladiator of their own at the same time. Whoever
 * has won can step in for somebody who has fallen, but it is always one against one. A gladiator that still stands when the
 * time is over fights on her side in the finale.
 *
 * <p>It has a single round. Before that everybody walks to a circle in their part of the arena, and the walls rise.
 * {@link StrixGamesPlan} knows where everything is, {@link StrixGamesWalls} builds it, and {@link StrixGamesDuel} is what
 * happens in one part.
 */
final class StrixGames extends StrixTrial {

    private enum Part { GATHER, RISE, DUEL, END }

    private static final Key BELL = Key.key("block.bell.use");
    private static final Key WON = Key.key("block.beacon.power_select");
    private static final Particle.DustOptions TRAIL = new Particle.DustOptions(Color.fromRGB(TelegraphStyle.BULWARK.primary()), 1.3f);

    private static final int GATHER = 90;
    /** The gladiators rise together with the last blocks. */
    private static final int GLADIATORS_AT = GATHER + 16;
    private static final int PRELUDE = GLADIATORS_AT + StrixPorcelainGladiator.SPAWN_TICKS + 4;
    private static final double CIRCLE = 2.5;
    private static final double STEP = 1.2;
    private static final int TRAIL_GAP = 5;
    private static final double TRAIL_LENGTH = 9;
    private static final double TRAIL_DOTS = 0.7;
    private static final float TRAIL_WIDTH = 0.5f;

    /** The walls stay clear above their heads for that much longer than her gaze takes. */
    private static final int CLEAR_AFTER_GAZE = 16;
    private static final int LOOKS_AFTER = 5;
    /** Whoever comes back to the fight needs their zone again. */
    private static final int ZONES_AGAIN = 10;
    /** In the finale he goes wherever the fight does. */
    private static final double FREE = 60;

    /** It strikes her at that tick, or as soon as she does not gaze any more. */
    private record Bolt(Location from, double share, int at) {
    }

    private StrixGamesPlan plan;
    private StrixGamesWalls walls;
    private final List<StrixGamesDuel> duels = new ArrayList<>();
    /** The sector in which each player has to stay, also if they have fallen. */
    private final Map<UUID, Integer> homes = new HashMap<>();
    private final Set<UUID> zoned = new HashSet<>();
    /** For those with the resource pack, in place of particles. */
    private final Map<UUID, ItemDisplay> trails = new HashMap<>();
    private final List<Bolt> bolts = new ArrayList<>();
    private Part part = Part.GATHER;
    private boolean gazed;
    private boolean won;
    private int ends;

    StrixGames(@NotNull StrixBoss her) {
        super(her);
    }

    @Override
    protected @NotNull Component name() {
        return Component.translatable("aether.strix.games");
    }

    @Override
    protected @NotNull Component rule() {
        return Component.translatable("aether.strix.games.rule");
    }

    @Override
    protected @NotNull Component task(int round) {
        return Component.translatable(switch (part) {
            case GATHER -> "aether.strix.games.gather";
            case RISE -> "aether.strix.games.rise";
            case DUEL -> "aether.strix.games.duel";
            case END -> won ? "aether.strix.games.won" : "aether.strix.games.lost";
        });
    }

    @Override
    protected int rounds() {
        return 1;
    }

    /** For all duels together. */
    @Override
    protected int time(int round) {
        return settings().games().ticks();
    }

    @Override
    protected int prelude(int round) {
        return PRELUDE;
    }

    /** Only asked when somebody has decided the round for testing. */
    @Override
    protected boolean isPassed(int solved) {
        return solved > 0;
    }

    // -- Everybody gets a place of their own

    @Override
    protected void begin(int round) {
        List<Player> players = List.copyOf(players());
        plan = StrixGamesPlan.of(players.size());
        walls = new StrixGamesWalls(this, plan, middle());
        for (int sector = 0; sector < plan.sectors(); sector++) duels.add(new StrixGamesDuel(sector));
        int[] places = plan.places(players.stream().limit(plan.sectors()).map(this::spot).toList());
        for (int i = 0; i < players.size(); i++) {
            UUID player = players.get(i).getUniqueId();
            // In the world there can be more than four. The others stand by.
            int sector = i < places.length ? places[i] : i % plan.sectors();
            homes.put(player, sector);
            if (i < places.length) duels.get(sector).duelist = player;
            circle(plan.start(sector), CIRCLE, viewer -> viewer.getUniqueId().equals(player)).lasting(GATHER);
        }
        for (int at = 1; at < GATHER; at++) {
            boolean dots = at % TRAIL_GAP == 0;
            later(at, () -> guide(dots));
        }
        later(GATHER, this::raise);
        later(GLADIATORS_AT, this::callGladiators);
    }

    private Telegraph circle(Spot spot, double radius, Predicate<Player> viewers) {
        return mark(Telegraph.circle(place(spot), radius).by(her.getBukkitLivingEntity()).aura().style(TelegraphStyle.BULWARK).onlyFor(viewers));
    }

    /** A blue trail from every player to their circle, as that can lie behind them. Nobody sees the trails of the others. */
    private void guide(boolean dots) {
        for (Player player : players()) {
            Location from = player.getLocation();
            from.setY(middle().getY() + 0.25);
            Vector way = place(plan.start(home(player))).toVector().subtract(from.toVector()).setY(0);
            double far = Math.min(way.length(), TRAIL_LENGTH);
            boolean painted = !PlainParticles.wantedBy(player);
            if (way.length() <= CIRCLE) {
                ItemDisplay trail = trails.remove(player.getUniqueId());
                if (trail != null) trail.remove();
                continue;
            }
            way.normalize();
            if (painted) {
                Vector begins = from.toVector().add(way), ends = from.toVector().add(way.multiply(far));
                ItemDisplay trail = trails.get(player.getUniqueId());
                if (trail != null) SkillModel.stretch(trail, begins, ends, TRAIL_WIDTH);
                else {
                    trail = SkillModel.beam(SkillLook.painted(her.getBukkitLivingEntity()), begins.toLocation(from.getWorld()), ends, "guardian", "beam_glow", TRAIL_WIDTH);
                    SkillVfx.showOnlyTo(trail, player);
                    trails.put(player.getUniqueId(), trail);
                }
            } else if (dots) {
                for (double along = 1; along < far; along += TRAIL_DOTS) player.spawnParticle(Particle.DUST, from.clone().add(way.clone().multiply(along)), 1, 0, 0, 0, 0, TRAIL);
            }
        }
    }

    private void stopGuiding() {
        trails.values().forEach(ItemDisplay::remove);
        trails.clear();
    }

    private void raise() {
        stopGuiding();
        if (part != Part.GATHER) return;
        part = Part.RISE;
        if (plan.isDivided()) {
            for (Player player : everybody()) {
                int home = home(player);
                Spot at = spot(player);
                boolean lost = players().contains(player) && plan.sectorAt(at.x(), at.z()) != home;
                // Whoever has fallen stays close to where they are, but not below a wall.
                if (lost || !plan.isClear(home, at.x(), at.z())) send(player, lost ? plan.start(home) : plan.free(home, at.x(), at.z()));
            }
        }
        walls.rise();
        lookAfter();
    }

    /** Equally much in every group, as a share of what she has. */
    private double gladiatorHealth() {
        AttributeInstance health = her.getAttribute(Attributes.MAX_HEALTH);
        double full = StrixGamesPlan.fullHealth(health.getBaseValue(), settings().games().perPlayer(), her.hostedGroup() > 0 ? her.hostedGroup() : her.everybody().size());
        // The server cuts off what is above its limit, and against a large group she has more than that.
        return settings().guardians().gladiatorHealth() * health.getAttribute().value().sanitizeValue(full) / her.getMaxHealth();
    }

    private void callGladiators() {
        double most = gladiatorHealth();
        int kind = random().nextInt(2);
        for (StrixGamesDuel duel : duels) {
            Location place = place(plan.rises(duel.sector));
            place.setDirection(place(plan.start(duel.sector)).subtract(place).toVector());
            String creature = (duel.sector + kind) % 2 == 0 ? "Strix_Murmillo" : "Strix_Retiarius";
            duel.gladiator = mob(creature, StrixPorcelainGladiator.class, place, most);
            if (duel.gladiator == null) continue;
            duel.gladiator.guard(place(plan.guards(duel.sector)), plan.leash());
            duel.gladiator.duel(duel.fighter(players()), her.gladiatorDamage());
        }
    }

    // -- The duels

    @Override
    protected void start(int round) {
        // Both have happened long ago, except when somebody skips the time before for testing.
        raise();
        if (duels.stream().allMatch(duel -> duel.gladiator == null)) callGladiators();
        part = Part.DUEL;
        play(BELL, 1.4f, 0.7f);
    }

    @Override
    protected void during(int round, int left) {
        strike();
        if (part == Part.END) {
            if (--ends <= 0 && bolts.isEmpty()) finish(won);
            return;
        }
        for (StrixGamesDuel duel : duels) if (!duel.over && (duel.gladiator == null || duel.gladiator.beaten())) win(duel);
        if (duels.stream().allMatch(duel -> duel.over)) {
            end(true);
            return;
        }
        handOn();
        duels.forEach(this::offer);
        keepApart();
        if (age() % LOOKS_AFTER == 0) lookAfter();
        advise();
        if (gazed || left > time(round) / 2) return;
        gazed = true;
        gaze();
        walls.crown(true);
        later(StrixGaze.TICKS + CLEAR_AFTER_GAZE, () -> walls.crown(false));
    }

    /** It is asked again in every tick until the walls are gone. */
    @Override
    protected void onTimeUp(int round) {
        if (part != Part.END) end(false);
    }

    private void win(StrixGamesDuel duel) {
        duel.over = true;
        if (duel.gladiator == null) return;
        bolts.add(new Bolt(duel.gladiator.getBukkitEntity().getLocation(), settings().games().damage() / duels.size(), age() + StrixPorcelainGladiator.SHATTERS_AT));
        remove(duel.gladiator);
        Player winner = duel.fighter(players());
        if (winner != null) play(winner.getLocation(), WON, 1.2f, 1.4f);
    }

    /** Every broken gladiator costs her something, as soon as he falls to pieces. */
    private void strike() {
        for (Bolt bolt : List.copyOf(bolts)) {
            if (age() < bolt.at || her.gaze().isComing()) continue;
            bolts.remove(bolt);
            wound(bolt.from, bolt.share);
        }
    }

    /** Nobody is attacked who has fallen or is gone. Somebody else who stands in the same sector goes on for them. */
    private void handOn() {
        for (StrixGamesDuel duel : duels) {
            if (duel.over || duel.gladiator == null) continue;
            Player fighter = duel.fighter(players());
            if (fighter == null) fighter = players().stream().filter(player -> home(player) == duel.sector && isIn(player, duel.sector)).findFirst().orElse(null);
            if (fighter != duel.gladiator.opponent()) duel.give(fighter);
        }
    }

    /** Whether nobody waits for them in their own sector. */
    private boolean isFree(Player player) {
        StrixGamesDuel duel = duels.get(home(player));
        return duel.over || duel.gladiator != null && duel.gladiator.opponent() != null && !duel.gladiator.opponent().equals(player);
    }

    /** Whether the door to that duel has opened for them. */
    private boolean isGuest(Player player, StrixGamesDuel duel) {
        return duel.door() != null && home(player) == duel.door().from() && isFree(player);
    }

    /** Opens a door for the closest player who could step in, and closes it behind them. */
    private void offer(StrixGamesDuel duel) {
        if (duel.door() == null) {
            if (duel.needsSomebody()) open(duel);
            return;
        }
        List<Player> guests = players().stream().filter(player -> isGuest(player, duel)).toList();
        for (Player guest : guests) {
            Spot at = spot(guest);
            if (!duel.needsSomebody() || !plan.isClear(duel.sector, at.x(), at.z())) continue;
            homes.put(guest.getUniqueId(), duel.sector);
            duel.give(guest);
            walls.watch(guest, false);
            isolate(guest);
            play(guest.getLocation(), BELL, 1.4f, 0.9f);
        }
        if (guests.isEmpty() || !duel.needsSomebody()) shut(duel);
    }

    private void open(StrixGamesDuel duel) {
        Location there = place(plan.guards(duel.sector));
        Player next = players().stream().filter(this::isFree).filter(player -> duels.stream().noneMatch(other -> isGuest(player, other)))
                .min(Comparator.comparingDouble(player -> away(player, there))).orElse(null);
        if (next == null) return;
        Spot at = spot(next);
        StrixGamesPlan.Door door = plan.door(home(next), duel.sector, at.x(), at.z());
        walls.open(door);
        duel.open(door, circle(door.step(), STEP, player -> isGuest(player, duel)));
    }

    /** Nobody may stand in it when it closes. */
    private void shut(StrixGamesDuel duel) {
        StrixGamesPlan.Door door = duel.door();
        duel.shut();
        for (Player player : everybody()) {
            Spot at = spot(player);
            if (door.has(at.x(), at.z())) send(player, plan.free(home(player), at.x(), at.z()));
        }
        keepApart();
        walls.shut(door);
    }

    /** Whoever does not fight right now, or has to do something special, reads something else than the others. */
    private void advise() {
        for (StrixGamesDuel duel : duels) {
            StrixPorcelainGladiator gladiator = duel.over ? null : duel.gladiator;
            if (gladiator == null || gladiator.opponent() == null || gladiator.advice() == null) continue;
            tell(gladiator.opponent(), Component.translatable(gladiator.advice()), OmenBar.Mood.CHANCE);
        }
        for (Player player : players()) {
            if (!isFree(player)) continue;
            StrixGamesDuel open = duels.stream().filter(duel -> isGuest(player, duel)).findFirst().orElse(null);
            if (open == null) tell(player, Component.translatable("aether.strix.games.watch"), OmenBar.Mood.DONE);
            else tell(player, Component.translatable("aether.strix.games.step", nameOf(open.duelist)), OmenBar.Mood.CHANCE);
        }
    }

    private static Component nameOf(UUID id) {
        Player player = id == null ? null : Bukkit.getPlayer(id);
        String name = player != null ? player.getName() : id == null ? null : Bukkit.getOfflinePlayer(id).getName();
        return Component.text(name == null ? "?" : name);
    }

    // -- The end

    private void end(boolean won) {
        this.won = won;
        part = Part.END;
        ends = StrixGamesWalls.SINK;
        leaveTheRest();
        takeDown();
    }

    /** Those who still stand wait for her to come down. */
    private void leaveTheRest() {
        for (StrixGamesDuel duel : duels) {
            if (duel.over) continue;
            duel.over = true;
            if (duel.gladiator == null || duel.gladiator.beaten()) continue;
            duel.gladiator.guard(place(plan.guards(duel.sector)), FREE);
            handOver(duel.gladiator);
        }
    }

    private void takeDown() {
        duels.forEach(StrixGamesDuel::shut);
        zones().releaseAll(her.getBukkitEntity());
        zoned.clear();
        if (walls != null) walls.sink();
    }

    /** If the fight ends here, whatever is still sinking is put back at once. */
    @Override
    protected void clear(int round) {
        stopGuiding();
        takeDown();
    }

    /** Only when somebody has lost the round for testing. Otherwise the gladiators are the punishment. */
    @Override
    protected int punish(int round) {
        leaveTheRest();
        return StrixGamesWalls.SINK;
    }

    // -- Everybody stays where they belong

    private Location place(Spot spot) {
        return middle().add(spot.x(), 0, spot.z());
    }

    private Spot spot(Player player) {
        Location middle = middle();
        return new Spot(player.getX() - middle.getX(), player.getZ() - middle.getZ());
    }

    private boolean isIn(Player player, int sector) {
        Spot at = spot(player);
        return plan.sectorAt(at.x(), at.z()) == sector;
    }

    /** Whoever does not have a sector yet belongs to the one they are in. */
    private int home(Player player) {
        return homes.computeIfAbsent(player.getUniqueId(), id -> {
            Spot at = spot(player);
            return plan.sectorAt(at.x(), at.z());
        });
    }

    /** Those who stand and those who have fallen. */
    private Set<Player> everybody() {
        Set<Player> everybody = new HashSet<>(her.everybody());
        everybody.addAll(players());
        return everybody;
    }

    private void send(Player player, Spot spot) {
        Location to = place(spot);
        to.setRotation(player.getYaw(), player.getPitch());
        player.setFallDistance(0);
        player.setVelocity(new Vector());
        player.teleport(to);
    }

    /** Some skills carry people over or through walls. Only an open door leads out of a sector. */
    private void keepApart() {
        if (!plan.isDivided()) return;
        for (Player player : everybody()) {
            int home = home(player);
            Spot at = spot(player);
            // Whoever comes back to the server stands in front of the door, and there may be a wall by now.
            if (isIn(player, home) && !plan.isInside(at.x(), at.z())) continue;
            boolean goes = duels.stream().anyMatch(duel -> isGuest(player, duel) && (duel.door().has(at.x(), at.z()) || isIn(player, duel.sector)));
            if (!goes) send(player, plan.free(home, at.x(), at.z()));
        }
    }

    /** What everybody sees, also those who have just come back. */
    private void lookAfter() {
        if (!plan.isDivided()) return;
        Set<Player> everybody = everybody();
        zoned.removeIf(id -> {
            Player player = Bukkit.getPlayer(id);
            if (player != null && everybody.contains(player)) return false;
            if (player != null) zones().release(player);
            return true;
        });
        for (Player player : everybody) {
            // Whoever has won sees how the others are doing.
            if (part == Part.DUEL) walls.watch(player, isWatching(player));
            if (age() % ZONES_AGAIN == 0 || !zoned.contains(player.getUniqueId())) isolate(player);
        }
    }

    private boolean isWatching(Player player) {
        return duels.get(home(player)).over;
    }

    /** They only see what is marked on the ground of their own sector, and whoever has won sees that of all of them. */
    private void isolate(Player player) {
        if (!plan.isDivided()) return;
        zoned.add(player.getUniqueId());
        int home = home(player);
        boolean all = isWatching(player);
        Location middle = middle();
        zones().isolate(player, her.getBukkitEntity(), place -> {
            double x = place.getX() - middle.getX(), up = place.getY() - middle.getY(), z = place.getZ() - middle.getZ();
            return all ? plan.isArena(x, up, z) : plan.isZone(home, x, up, z);
        });
    }

    private static TelegraphManager zones() {
        return Spellbook.getInstance().getTelegraphManager();
    }
}
