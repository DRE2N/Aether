package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.boss.StrixScalesPuzzle.Weight;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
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
 * The trial of the court. She throws weights onto the great scales, and everybody who stands in one of the two pans in the
 * floor weighs as well. When her hammer falls, the beam has to be level. In the second and third round somebody is heavier
 * than the others, and in the third she throws one more weight shortly before the end.
 *
 * <p>{@link StrixScalesPuzzle} only makes riddles that can be solved with everybody in a pan. Nobody has to stand outside,
 * but whoever does simply does not count, and a level beam is level.
 */
final class StrixScales extends StrixTrial {

    private static final double PAN_AWAY = 9;
    static final double PAN = 5;
    private static final int PLINTH_REACH = 2;

    /** The old weights are gone before the first new one falls. */
    private static final int LEAD = 30;
    private static final int PER_WEIGHT = 14;
    private static final int TAIL = 24;
    /** She lets go, and it takes that long until it is above the pan. */
    private static final int THROW_TICKS = 8;
    /** Ticks before the hammer. */
    static final int LAST_WEIGHT = 100;
    /** From then on nobody could react to another weight any more. */
    private static final int LAST_MEND = 60;
    static final int VERDICT_TICKS = 20;

    private static final double TOTAL_AWAY = 13;
    private static final double TOTAL_UP = 3.4;
    private static final float TOTAL_SIZE = 6;
    private static final double HEAD_UP = 2.5;
    private static final float ONE_SIZE = 2;
    private static final float BURDEN_SIZE = 4;
    private static final TextColor PLAIN = TextColor.color(0xF2F5FA);
    private static final TextColor LEVEL = TextColor.color(0xFFD54A);
    private static final TextColor BURDEN = TextColor.color(0x7FB6FF);

    private static final Key THROW = Key.key("entity.snowball.throw");
    private static final Key LANDS = Key.key("block.decorated_pot.place");
    private static final Key CLEARS = Key.key("block.decorated_pot.shatter");
    private static final Key STEPS_IN = Key.key("block.decorated_pot.hit");
    private static final Key IS_LEVEL = Key.key("block.amethyst_block.chime");
    private static final Key TILTS = Key.key("block.chain.place");
    private static final Key VERDICT = Key.key("item.mace.smash_ground_heavy");

    private final StrixScalesBeam beam;
    private final StrixScalesNumbers numbers = new StrixScalesNumbers();
    private final Map<UUID, Integer> sides = new HashMap<>();
    private @Nullable UUID carrier;
    private int burden = 1;
    private int heavy;
    private boolean begun;
    private boolean lastThrown;
    /** Everything she has thrown in this round or is about to throw. */
    private List<Weight> thrown = List.of();

    StrixScales(@NotNull StrixBoss her) {
        super(her);
        raisePlinth();
        beam = new StrixScalesBeam(middle().add(0, 1, 0), (model, place) -> prop(model, place, StrixScalesBeam.SIZE));
        later(1, this::watch);
    }

    private void raisePlinth() {
        Location middle = middle();
        // Those who have fallen as well, or they get up inside it.
        for (Player player : her.everybody()) {
            Location place = player.getLocation();
            double aside = Math.max(Math.abs(place.getX() - middle.getX()), Math.abs(place.getZ() - middle.getZ()));
            if (aside < PLINTH_REACH + 0.9 && place.getY() < middle.getY() + 1) player.teleport(place.add(0, middle.getY() + 1 - place.getY(), 0));
        }
        for (int x = -PLINTH_REACH; x <= PLINTH_REACH; x++) {
            for (int z = -PLINTH_REACH; z <= PLINTH_REACH; z++) blocks().set(middle.clone().add(x, 0, z).getBlock(), StrixScalesBeam.plinth(x, z, PLINTH_REACH));
        }
    }

    @Override
    protected @NotNull Component name() {
        return Component.translatable("aether.strix.scales");
    }

    @Override
    protected @NotNull Component rule() {
        return Component.translatable("aether.strix.scales.rule");
    }

    @Override
    protected @NotNull Component task(int round) {
        if (round == 2 && isRunning()) return Component.translatable("aether.strix.scales." + (lastThrown ? "again" : "more"));
        Player loaded = carrier();
        if (loaded != null) return Component.translatable("aether.strix.scales.burden", loaded.name(), Component.text(burden));
        return Component.translatable("aether.strix.scales.task");
    }

    @Override
    protected int time(int round) {
        return settings().scales().ticks();
    }

    // -- She accuses

    @Override
    protected int prelude(int round) {
        return LEAD + thrown.size() * PER_WEIGHT + TAIL;
    }

    @Override
    protected void begin(int round) {
        begun = true;
        lastThrown = false;
        if (beam.load(true) + beam.load(false) > 0) play(CLEARS, 1, 0.8f);
        beam.empty();
        List<Player> group = new ArrayList<>(players());
        Collections.shuffle(group, random());
        int[] stands = group.isEmpty() ? new int[1] : group.stream().mapToInt(this::sideOf).toArray();
        StrixScalesPuzzle.Riddle riddle = StrixScalesPuzzle.create(round, stands, random());
        burden = riddle.burden();
        carrier = burden > 1 && !group.isEmpty() ? group.getFirst().getUniqueId() : null;
        thrown = new ArrayList<>(riddle.weights());
        Collections.shuffle(thrown, random());
        for (int i = 0; i < thrown.size(); i++) {
            Weight weight = thrown.get(i);
            later(LEAD + i * PER_WEIGHT, () -> toss(weight));
        }
    }

    /** Porcelain flies from her to the pan, and the weight falls onto it. */
    private void toss(Weight weight) {
        StrixPorcelainShards.volley(her.eyes(), beam.place(weight.left(), 0).add(0, 4, 0), 3, THROW_TICKS);
        play(THROW, 1.2f, 0.6f);
        later(THROW_TICKS, () -> {
            beam.drop(weight);
            play(LANDS, 1.6f, 1.1f - 0.12f * weight.pips());
        });
    }

    // -- They level it

    @Override
    protected void start(int round) {
        here(pan(true), PAN);
        here(pan(false), PAN);
    }

    @Override
    protected void during(int round, int left) {
        if (left > LAST_MEND && left % 10 == 0) mend();
        if (round == 2 && !lastThrown && left <= LAST_WEIGHT + THROW_TICKS) throwLast();
        // Gestures are shown one tick later than she decides to make them.
        if (left == StrixMoves.GAVEL_AT + 1) gavel();
        if (heavy == 0) {
            // Not while another weight is still to come.
            boolean stays = beam.difference() == promised() && (round != 2 || lastThrown);
            if (stays) players().forEach(player -> tell(player, Component.translatable("aether.strix.scales.level"), OmenBar.Mood.DONE));
        }
        Player loaded = carrier();
        if (loaded != null && heavy != 0 && (round != 2 || !lastThrown)) tell(loaded, Component.translatable("aether.strix.scales.burden.you", Component.text(burden)), OmenBar.Mood.CHANCE);
    }

    private void throwLast() {
        lastThrown = true;
        add(StrixScalesPuzzle.last(weights(), promised(), standing(), this::hasRoom, random()));
    }

    /** Somebody has fallen, or is back. */
    private void mend() {
        add(StrixScalesPuzzle.mend(weights(), promised(), this::hasRoom));
    }

    private void add(@Nullable Weight weight) {
        if (weight == null) return;
        thrown.add(weight);
        toss(weight);
    }

    /** What the weights will weigh once all of them have landed. */
    private int promised() {
        return thrown.stream().mapToInt(Weight::difference).sum();
    }

    private boolean hasRoom(boolean left) {
        return thrown.stream().filter(weight -> weight.left() == left).count() < StrixScalesPuzzle.PLACES;
    }

    @Override
    protected void onTimeUp(int round) {
        if (difference() == 0) solve(beam.top());
        else fail();
    }

    /** The verdict strikes both pans. It is quick, because her hammer has been in the air for a while. */
    @Override
    protected int punish(int round) {
        for (boolean left : List.of(true, false)) {
            Location pan = pan(left);
            for (Player player : players()) if (away(player, pan) <= PAN) cue(player, VERDICT_TICKS);
            blasts.strike(her.getBukkitLivingEntity(), Blasts.Area.circle(pan, PAN), VERDICT_TICKS, TelegraphVolume.PILLAR, hit -> {
                play(pan, VERDICT, 2, 0.7f);
                StrixPorcelainShards.dust(pan.clone().add(0, 0.5, 0), 60, 2.5);
                hit.forEach(player -> her.hurt(player, settings().trials().failDamage(), 0.4));
            });
        }
        return VERDICT_TICKS + 10;
    }

    // -- What everybody sees all the time

    /** Goes on until the trial is over. The scales also move while she throws, and after her hammer has fallen. */
    private void watch() {
        later(1, this::watch);
        int before = heavy;
        for (Player player : players()) {
            int side = sideOf(player);
            Integer old = sides.put(player.getUniqueId(), side);
            if (side != 0 && old != null && old != side) play(pan(side < 0), STEPS_IN, 1.6f, side < 0 ? 0.7f : 1.1f);
            boolean loaded = player.getUniqueId().equals(carrier);
            // A burden can be seen before its carrier has chosen a side.
            if (begun && (side != 0 || loaded)) {
                numbers.show(player.getUniqueId(), player.getLocation().add(0, player.getHeight() - 1.8 + HEAD_UP, 0), weightOf(player), loaded ? BURDEN : PLAIN, loaded ? BURDEN_SIZE : ONE_SIZE);
            }
        }
        sides.keySet().removeIf(id -> players().stream().noneMatch(player -> player.getUniqueId().equals(id)));
        heavy = Integer.signum(-difference());
        beam.tick(heavy);
        if (begun) {
            TextColor color = heavy == 0 ? LEVEL : PLAIN;
            for (boolean left : List.of(true, false)) numbers.show(left, middle().add(left ? -TOTAL_AWAY : TOTAL_AWAY, TOTAL_UP, 0), total(left), color, TOTAL_SIZE);
        }
        numbers.tick();
        if (before != heavy && isRunning()) play(heavy == 0 ? IS_LEVEL : TILTS, heavy == 0 ? 1.6f : 1, heavy == 0 ? 1.2f : 0.7f);
    }

    private Location pan(boolean left) {
        return middle().add(left ? -PAN_AWAY : PAN_AWAY, 0, 0);
    }

    /** -1 for the dark pan in the west, 1 for the bright one in the east, 0 for none. */
    private int sideOf(Player player) {
        return away(player, pan(true)) <= PAN ? -1 : away(player, pan(false)) <= PAN ? 1 : 0;
    }

    private int weightOf(Player player) {
        return player.getUniqueId().equals(carrier) ? burden : 1;
    }

    private @Nullable Player carrier() {
        return players().stream().filter(player -> player.getUniqueId().equals(carrier)).findFirst().orElse(null);
    }

    private int[] weights() {
        return players().stream().mapToInt(this::weightOf).toArray();
    }

    private int standing() {
        return StrixScalesPuzzle.standing(weights(), players().stream().mapToInt(this::sideOf).toArray());
    }

    /** What the left side weighs more than the right one, together with everybody in the pans. */
    private int difference() {
        return beam.difference() - standing();
    }

    private int total(boolean left) {
        return beam.load(left) + players().stream().filter(player -> sideOf(player) == (left ? -1 : 1)).mapToInt(this::weightOf).sum();
    }

    // -- What is left of a round

    /** The plans are gone, but the scales go on. Everything on them stays until the next round, or they would tilt again. */
    @Override
    protected void clear(int round) {
        later(1, this::watch);
    }

    @Override
    protected void onClose() {
        super.onClose();
        numbers.clear();
    }
}
