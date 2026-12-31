package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.boss.StrixScalesPuzzle.Weight;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The trial of the court. She throws weights onto the great scales, and more of them around the hall. The players carry those
 * to the two pans in the floor, where they stay, and everybody who stands in a pan weighs as well. When her hammer falls, the
 * beam has to be level. It falls when the time is up, or earlier once the beam has been level for a while.
 *
 * <p>In the first round the sums stand beside the pans, later only the beam tells which side is heavier. In the second round
 * somebody is heavier than the others. In the third nobody can see what one of her weights weighs, and she throws one more
 * as soon as the beam is level, or shortly before the end.
 *
 * <p>{@link StrixScalesPuzzle} only makes riddles that can be solved, and {@link StrixScalesFloor} knows who carries what.
 */
final class StrixScales extends StrixTrial {

    static final double PAN_AWAY = 9;
    static final double PAN = 5;
    private static final int PLINTH_REACH = 2;

    /** The old weights are gone before the first new one falls. */
    private static final int LEAD = 30;
    private static final int PER_WEIGHT = 14;
    /** Those on the floor come faster, because everybody has the whole round to look at them. */
    private static final int PER_LOOSE = 6;
    private static final int TAIL = 24;
    /** She lets go, and it takes that long until it is above the pan. */
    private static final int THROW_TICKS = 8;
    /** Ticks before the hammer. */
    static final int LAST_WEIGHT = 120;
    /** The beam is level and not only on its way from one side to the other. */
    private static final int SETTLED = 10;
    /** Her hammer falls once the beam has been level for that long. */
    static final int HOLD = 60;
    /** Ticks from the moment she lifts it, which everybody only sees one tick later. */
    private static final int GAVEL_TICKS = StrixMoves.GAVEL_AT + 1;
    /** Time enough to pick something up first. */
    private static final int GAZE_FROM = 40;
    private static final int GAZE_BEFORE_END = StrixGaze.TICKS + 20;
    static final int VERDICT_TICKS = 20;
    private static final int LAST = StrixScalesPuzzle.LAST_ROUND;

    private static final double TOTAL_AWAY = 13;
    private static final double TOTAL_UP = 3.4;
    private static final float TOTAL_SIZE = 6;
    private static final double HEAD_UP = 2.5;
    /** Above a weight that somebody carries. */
    private static final double LOAD_UP = 2.8;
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
    private boolean gazed;
    /** Everything that lies on the scales or is about to fall onto them. */
    private List<Weight> thrown = new ArrayList<>();
    private final StrixScalesFloor floor;
    private int loose;
    /** How many weights they have put onto the pans. */
    private int carried;
    /** Ticks for which the beam has been level. */
    private int level;
    /** Ticks until her hammer falls, or 0 while she does not lift it. */
    private int falls;
    private int group = 1;
    private boolean mending;
    /** Ticks since they may carry. */
    private int open;
    private boolean judged;

    StrixScales(@NotNull StrixBoss her) {
        super(her);
        raisePlinth();
        floor = new StrixScalesFloor(this, new StrixScalesFloor.Pans() {
            @Override
            public int sideOf(@NotNull Player player) {
                return StrixScales.this.sideOf(player);
            }

            @Override
            public void put(@NotNull Player player, boolean left, int pips) {
                StrixScales.this.put(left, pips);
            }
        });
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
        if (round == LAST && isRunning()) return Component.translatable("aether.strix.scales." + (lastThrown ? "again" : "more"));
        if (!isRunning() && round > 0) return Component.translatable("aether.strix.scales." + (round == LAST ? "veiled" : "count"));
        Player loaded = carrier();
        if (loaded != null) return Component.translatable("aether.strix.scales.burden", loaded.name(), Component.text(burden));
        return Component.translatable("aether.strix.scales.task");
    }

    @Override
    protected int time(int round) {
        group = size();
        List<StrixScalesTime.Load> loads = floor.loads();
        int needed = StrixScalesTime.needed(promised(), loads, weights(), StrixScalesPuzzle.MOST_CARRIES * group);
        // Because of the last weight somebody usually has to walk once more.
        if (round == LAST && !lastThrown) needed += StrixScalesTime.LAST_WEIGHT + StrixScalesTime.oneMore(loads);
        // What is left after a group without mistakes is through is the same share for every group and every riddle.
        return (int) Math.round(needed / settings().scales().needed());
    }

    // -- She accuses

    @Override
    protected int prelude(int round) {
        return LEAD + thrown.size() * PER_WEIGHT + loose * PER_LOOSE + TAIL;
    }

    @Override
    protected void begin(int round) {
        begun = true;
        lastThrown = gazed = mending = judged = false;
        level = falls = carried = open = 0;
        if (beam.load(true) + beam.load(false) > 0) play(CLEARS, 1, 0.8f);
        beam.empty();
        floor.clear();
        StrixScalesPuzzle.Riddle riddle = StrixScalesPuzzle.create(round, size(), random());
        burden = riddle.burden();
        carrier = burden > 1 && !players().isEmpty() ? players().get(random().nextInt(players().size())).getUniqueId() : null;
        thrown = new ArrayList<>(riddle.weights());
        for (int i = 0; i < thrown.size(); i++) {
            Weight weight = thrown.get(i);
            boolean hidden = i == riddle.veiled();
            later(LEAD + i * PER_WEIGHT, () -> toss(weight, hidden));
        }
        floor.lay(riddle.floor());
        loose = riddle.floor().size();
        for (int i = 0; i < loose; i++) {
            int number = i;
            later(LEAD + thrown.size() * PER_WEIGHT + i * PER_LOOSE, () -> floor.land(number));
        }
    }

    /** Porcelain flies from her to the pan, and the weight falls onto it. */
    private void toss(Weight weight, boolean hidden) {
        StrixPorcelainShards.volley(her.eyes(), beam.place(weight.left()).add(0, 4, 0), 3, THROW_TICKS);
        play(THROW, 1.2f, 0.6f);
        later(THROW_TICKS, () -> drop(weight, hidden));
    }

    private void drop(Weight weight, boolean hidden) {
        beam.drop(weight, hidden);
        // The sound would give away what is below the cloth.
        play(LANDS, 1.6f, 1.1f - 0.12f * (hidden ? StrixScalesPuzzle.MOST_PIPS / 2 : weight.pips()));
    }

    // -- They level it

    @Override
    protected void start(int round) {
        here(pan(true), PAN);
        here(pan(false), PAN);
        floor.open();
    }

    /** Somebody has brought a weight. It stays, so too much on one side can only be balanced on the other. */
    private void put(boolean left, int pips) {
        Weight weight = new Weight(left, pips);
        thrown.add(weight);
        carried++;
        drop(weight, false);
    }

    @Override
    protected void during(int round, int left) {
        open++;
        floor.tick(players());
        if (size() < group) {
            mending = true;
            mend();
            atLeast(time(round));
        }
        group = size();
        if (mending) mend();
        level = difference() == 0 && beam.difference() == promised() ? level + 1 : 0;
        if (round == LAST && !lastThrown && (left <= LAST_WEIGHT + THROW_TICKS || level >= SETTLED)) throwLast();
        if (round > 0 && !gazed && open >= GAZE_FROM && left > GAZE_BEFORE_END && floor.isAnybodyCarrying()) {
            gazed = true;
            gaze();
        }
        strike(round, left);
        for (Player player : players()) advise(round, player);
    }

    private void advise(int round, Player player) {
        // Not while another weight is still to come.
        if (level > 0 && (round != LAST || lastThrown)) tell(player, Component.translatable("aether.strix.scales.level"), OmenBar.Mood.DONE);
        else if (floor.isCarrying(player.getUniqueId())) tell(player, Component.translatable("aether.strix.scales.carry"), OmenBar.Mood.CHANCE);
        else if (player.getUniqueId().equals(carrier)) tell(player, Component.translatable("aether.strix.scales.burden.you", Component.text(burden)), OmenBar.Mood.CHANCE);
    }

    /** Her hammer falls at the end, or as soon as the beam has been level for long enough. If it tilts again before that, nothing happens. */
    private void strike(int round, int left) {
        boolean stays = level >= HOLD - GAVEL_TICKS && (round != LAST || lastThrown);
        if (falls == 0 && left >= GAVEL_TICKS && (left == GAVEL_TICKS || stays)) {
            gavel();
            falls = GAVEL_TICKS;
        } else if (falls > 0 && --falls == 0 && level >= HOLD) {
            solve(beam.top());
        }
    }

    private void throwLast() {
        lastThrown = true;
        int carries = Math.max(0, StrixScalesPuzzle.MOST_CARRIES * size() - carried);
        add(StrixScalesPuzzle.last(weights(), promised(), standing(), floor.left(), carries, random()));
    }

    /** Somebody has fallen. She does not make it easier for those who have only made mistakes. */
    private void mend() {
        Weight weight = StrixScalesPuzzle.mend(weights(), promised(), floor.left(), StrixScalesPuzzle.MOST_CARRIES * size());
        if (weight == null) mending = false;
        else if (promised() == beam.difference()) add(weight);
    }

    private void add(Weight weight) {
        thrown.add(weight);
        level = 0;
        toss(weight, false);
    }

    /** What the weights will weigh once all of them have landed. */
    private int promised() {
        return thrown.stream().mapToInt(Weight::difference).sum();
    }

    @Override
    protected void onTimeUp(int round) {
        if (difference() == 0) solve(beam.top());
        else fail();
    }

    /** The verdict strikes everybody, wherever they stand. It is quick, because her hammer has been in the air for a while. */
    @Override
    protected int punish(int round) {
        players().forEach(player -> cue(player, VERDICT_TICKS));
        later(VERDICT_TICKS, () -> {
            play(VERDICT, 1.6f, 0.7f);
            for (boolean left : List.of(true, false)) {
                mark(Telegraph.circle(pan(left), PAN).by(her.getBukkitLivingEntity()).style(TelegraphStyle.PYRE).strike(12));
                StrixPorcelainShards.dust(pan(left).add(0, 0.5, 0), 60, 2.5);
            }
            for (Player player : players()) her.hurt(player, settings().trials().failDamage(), 0.4);
        });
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
            if (begun && (side != 0 && showsSums() || loaded)) {
                double up = player.getHeight() - 1.8 + HEAD_UP + (floor.isCarrying(player.getUniqueId()) ? LOAD_UP : 0);
                numbers.show(player.getUniqueId(), player.getLocation().add(0, up, 0), weightOf(player), loaded ? BURDEN : PLAIN, loaded ? BURDEN_SIZE : ONE_SIZE);
            }
        }
        sides.keySet().removeIf(id -> players().stream().noneMatch(player -> player.getUniqueId().equals(id)));
        heavy = Integer.signum(-difference());
        beam.tick(heavy);
        if (showsSums()) {
            TextColor color = heavy == 0 ? LEVEL : PLAIN;
            for (boolean left : List.of(true, false)) numbers.show(left, middle().add(left ? -TOTAL_AWAY : TOTAL_AWAY, TOTAL_UP, 0), total(left), color, TOTAL_SIZE);
        }
        numbers.tick();
        if (before != heavy && isRunning()) play(heavy == 0 ? IS_LEVEL : TILTS, heavy == 0 ? 1.6f : 1, heavy == 0 ? 1.2f : 0.7f);
    }

    /** After her hammer has fallen everybody may see why it was right or wrong. */
    private boolean showsSums() {
        return begun && (round() == 0 || judged);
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
        floor.close();
        judged = true;
        beam.unveil(this::later);
        later(1, this::watch);
    }

    @Override
    protected void onClose() {
        super.onClose();
        floor.close();
        numbers.clear();
    }
}
