package de.erethon.aether.creature.boss;

import de.erethon.hecate.combat.DodgeLimits;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.spells.vfx.ModelProp;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The weights around the {@link StrixScales} and everybody who carries one. Whoever stands beside a weight for a moment lifts
 * it above their head, and whoever stands in a pan with it puts it down there. Somebody who carries cannot dodge.
 */
final class StrixScalesFloor {

    /** What happens with a weight that somebody brings to a pan. */
    interface Pans {

        /** -1 for the left one, 1 for the right one, 0 for none. */
        int sideOf(@NotNull Player player);

        void put(@NotNull Player player, boolean left, int pips);
    }

    /** Angles at which a weight can lie. Beside the pans, and not below her or in front of the door. */
    static final List<Integer> PLACES = List.of(30, 60, 90, 120, 150, 210, 240, 270, 300, 330);
    static final double RADIUS = StrixHalls.PLACE_RADIUS;
    static final double CIRCLE = 1.5;
    /** Ticks that somebody has to stand still to lift a weight or to put it down. */
    static final int STAND = 10;
    /** Whoever runs through a pan on their way to the other one is further than this after that time. */
    private static final double STILL = 1;
    private static final double SHOULDER = 0.3;
    private static final double HEAD_GAP = 0.35;
    static final int DROP_TICKS = 10;

    private static final Key LANDS = Key.key("block.decorated_pot.place");
    private static final Key LIFTS = Key.key("item.armor.equip_generic");

    private static final class Piece {
        private final int pips;
        private final Location place;
        private @Nullable ModelProp model;
        private @Nullable Telegraph circle;
        private @Nullable UUID carrier;

        private Piece(int pips, Location place) {
            this.pips = pips;
            this.place = place;
        }
    }

    private static final class Stand {
        private final Object where;
        private double x;
        private double z;
        private int ticks;

        private Stand(Object where, Player player) {
            this.where = where;
            begin(player);
        }

        private void begin(Player player) {
            x = player.getX();
            z = player.getZ();
            ticks = 0;
        }
    }

    private final StrixScales trial;
    private final Pans pans;
    private final List<Piece> pieces = new ArrayList<>();
    private final Map<UUID, Stand> stands = new HashMap<>();
    /** What somebody has just put back. They have to leave its circle before they can lift it again. */
    private final Map<UUID, Piece> leaves = new HashMap<>();
    private boolean open;

    StrixScalesFloor(@NotNull StrixScales trial, @NotNull Pans pans) {
        this.trial = trial;
        this.pans = pans;
    }

    // -- What lies there

    /** Chooses places for these weights. They fall one after the other with {@link #land}. */
    void lay(@NotNull List<Integer> weights) {
        List<Integer> places = new ArrayList<>(PLACES);
        Collections.shuffle(places, StrixSection.random());
        for (int i = 0; i < weights.size(); i++) pieces.add(new Piece(weights.get(i), StrixHalls.at(trial.middle(), places.get(i), RADIUS)));
    }

    void land(int number) {
        if (number >= pieces.size() || pieces.get(number).model != null) return;
        Piece piece = pieces.get(number);
        piece.model = trial.prop("strix_weight_" + piece.pips, piece.place, StrixScalesBeam.SIZE);
        fall(piece);
    }

    private void fall(Piece piece) {
        if (piece.model != null) {
            piece.model.move(piece.place);
            piece.model.play("drop", DROP_TICKS, "idle");
        }
        trial.play(piece.place, LANDS, 1.3f, 1.1f - 0.12f * piece.pips);
    }

    /** From now on they can be carried. */
    void open() {
        open = true;
        for (int i = 0; i < pieces.size(); i++) land(i);
        pieces.forEach(this::invite);
    }

    private void invite(Piece piece) {
        if (piece.circle == null) piece.circle = trial.here(piece.place, CIRCLE);
    }

    private void dismiss(Piece piece) {
        if (piece.circle != null) piece.circle.close();
        piece.circle = null;
    }

    /** Everything that is not on a pan, also what somebody carries right now. */
    @NotNull List<Integer> left() {
        return pieces.stream().map(piece -> piece.pips).toList();
    }

    @NotNull List<StrixScalesTime.Load> loads() {
        Location middle = trial.middle();
        return pieces.stream().map(piece -> new StrixScalesTime.Load(piece.place.getX() - middle.getX(), piece.place.getZ() - middle.getZ(), piece.pips)).toList();
    }

    boolean isCarrying(@NotNull UUID player) {
        return held(player) != null;
    }

    boolean isAnybodyCarrying() {
        return pieces.stream().anyMatch(piece -> piece.carrier != null);
    }

    private @Nullable Piece held(UUID player) {
        return pieces.stream().filter(piece -> player.equals(piece.carrier)).findFirst().orElse(null);
    }

    // -- Carrying

    /** To be called every tick with everybody who can carry. */
    void tick(@NotNull List<Player> players) {
        if (!open) return;
        for (Piece piece : List.copyOf(pieces)) {
            if (piece.carrier != null && players.stream().noneMatch(player -> player.getUniqueId().equals(piece.carrier))) putBack(piece);
        }
        for (Player player : players) {
            Piece held = held(player.getUniqueId());
            if (held == null) look(player);
            else carry(player, held);
        }
    }

    private void look(Player player) {
        Piece near = pieces.stream().filter(piece -> piece.carrier == null && StrixSection.away(player, piece.place) <= CIRCLE + SHOULDER).findFirst().orElse(null);
        if (leaves.get(player.getUniqueId()) != near) leaves.remove(player.getUniqueId());
        if (near == null || leaves.containsKey(player.getUniqueId()) || player.isSneaking()) stands.remove(player.getUniqueId());
        else if (hasStood(player, near)) lift(player, near);
    }

    private void carry(Player player, Piece piece) {
        if (player.isSneaking()) {
            putBack(piece);
            return;
        }
        if (piece.model != null) piece.model.move(above(player));
        int side = pans.sideOf(player);
        if (side == 0) stands.remove(player.getUniqueId());
        else if (hasStood(player, side)) {
            release(piece);
            pieces.remove(piece);
            if (piece.model != null) piece.model.remove();
            pans.put(player, side < 0, piece.pips);
        }
    }

    private boolean hasStood(Player player, Object where) {
        Stand stand = stands.get(player.getUniqueId());
        if (stand == null || !stand.where.equals(where)) stands.put(player.getUniqueId(), stand = new Stand(where, player));
        if (Math.hypot(player.getX() - stand.x, player.getZ() - stand.z) > STILL) stand.begin(player);
        return ++stand.ticks >= STAND;
    }

    private static Location above(Player player) {
        Location place = player.getLocation().add(0, player.getHeight() + HEAD_GAP, 0);
        place.setPitch(0);
        return place;
    }

    private void lift(Player player, Piece piece) {
        piece.carrier = player.getUniqueId();
        stands.remove(player.getUniqueId());
        dismiss(piece);
        if (piece.model != null) {
            piece.model.pose("idle");
            piece.model.move(above(player));
        }
        DodgeLimits.set(player, 0, trial.her.getBukkitEntity());
        trial.play(player.getLocation(), LIFTS, 1.6f, 0.8f);
    }

    private void putBack(Piece piece) {
        if (piece.carrier != null) leaves.put(piece.carrier, piece);
        release(piece);
        fall(piece);
        if (open) invite(piece);
    }

    private void release(Piece piece) {
        if (piece.carrier == null) return;
        Player player = Bukkit.getPlayer(piece.carrier);
        if (player != null) DodgeLimits.lift(player);
        stands.remove(piece.carrier);
        piece.carrier = null;
    }

    // -- What is left of a round

    /** Nobody carries anything any more, and what is on the floor stays there. The marks are gone already. */
    void close() {
        open = false;
        for (Piece piece : pieces) {
            piece.circle = null;
            if (piece.carrier != null) putBack(piece);
        }
        stands.clear();
        leaves.clear();
    }

    void clear() {
        close();
        for (Piece piece : pieces) {
            if (piece.model == null) continue;
            StrixPorcelainShards.dust(trial.her.getBukkitLivingEntity(), piece.place.clone().add(0, 0.8, 0), 25, 0.5);
            piece.model.remove();
        }
        pieces.clear();
    }
}
