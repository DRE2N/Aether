package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.boss.StrixDictationSigns.Sign;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import de.erethon.spellbook.spells.vfx.ModelProp;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The trial of the library. Six desks carry a sign each. She reads some of the signs aloud, and then the players have to
 * step in front of these desks in the same order, and nobody twice in a row. In the first round the signs stay where they
 * are. Later the books slam shut after she has read, and ink falls from the ceiling. In the last round the shut books fly
 * to other desks before anybody may answer.
 */
final class StrixDictation extends StrixTrial {

    private static final int LAST_ROUND = 2;

    private static final double DESK_SIZE = 1.25;
    /** The circle lies in front of the desk, on the side of the middle. */
    private static final double CIRCLE_AHEAD = 2.2;
    static final double CIRCLE = 2;
    /** From the middle of the hall to the middle of a circle. */
    static final double CIRCLE_RADIUS = StrixHalls.PLACE_RADIUS - CIRCLE_AHEAD;
    /** Whoever touches the edge stands inside. */
    private static final double SHOULDER = 0.3;
    static final double INSIDE = CIRCLE + SHOULDER;
    private static final double SIGN_UP = 4;
    private static final float SIGN_SIZE = 1.9f;
    private static final float PULSE_SIZE = 2.8f;

    /** Where the sign that she reads floats, and later the steps that the group has made. */
    private static final double READ_UP = 11.5;
    private static final double READ_NORTH = 13;
    private static final float READ_SIZE = 3.6f;
    private static final float STEP_SIZE = 1.8f;
    private static final double STEP_GAP = 2.4;

    /** Everybody can look around before she reads. */
    private static final int LEAD = 40;
    /** Between two signs there is nothing to see for a moment, or two of them would look like one that changes. */
    private static final int SIGN_GAP = 4;
    private static final int TAIL = 10;

    /** The books are shut and lie still before the first two take off. */
    private static final int SWAP_FIRST = 16;
    static final int SWAP_TICKS = 18;
    /** From one swap to the next, so that everybody can look for the next two books. */
    private static final int SWAP_EVERY = SWAP_TICKS + 6;

    private static final double SPLASH = 3;
    static final double DROP = 3;
    static final int DROP_TICKS = 20;
    private static final int DROP_FALLS = 9;
    private static final double DROP_FROM = 9;
    private static final int DROP_FIRST = 40;
    private static final int DROP_EVERY = 60;
    private static final int WAVE_TICKS = 10;

    private static final int SLAM = 8;
    private static final int UNFOLD = 12;

    private static final Key BOOK_SHUT = Key.key("block.wooden_trapdoor.close");
    private static final Key BOOK_OPEN = Key.key("item.book.page_turn");
    private static final Key RIGHT = Key.key("entity.experience_orb.pickup");
    private static final Key WRONG = Key.key("block.note_block.didgeridoo");
    private static final Key INK = Key.key("entity.squid.squirt");
    private static final Key DRIP = Key.key("block.pointed_dripstone.drip_water");
    private static final Key WAVE = Key.key("entity.elder_guardian.flop");
    private static final Key TAKES_OFF = Key.key("entity.phantom.flap");

    private final class Desk {
        private final Location circle;
        private final Location above;
        private final @Nullable ModelProp model;
        private Sign sign = Sign.HEART;
        private boolean open = true;
        private @Nullable ItemDisplay shown;
        private @Nullable Telegraph blue;
        /** What whoever has to wait sees instead. */
        private @Nullable Telegraph grey;
        private @Nullable Telegraph filling;

        private Desk(int angle) {
            Location place = StrixHalls.at(middle(), angle, StrixHalls.PLACE_RADIUS);
            circle = StrixHalls.at(middle(), angle, CIRCLE_RADIUS);
            above = place.clone().add(0, SIGN_UP, 0);
            model = prop("strix_lectern", place, DESK_SIZE);
            if (model != null) model.pose("open");
        }

        private void open() {
            if (shown == null) shown = signs.show(above, sign, SIGN_SIZE);
            if (open) return;
            open = true;
            if (model != null) model.play("unfold", UNFOLD, "open");
        }

        private void shut() {
            signs.remove(shown);
            shown = null;
            if (!open) return;
            open = false;
            if (model != null) model.play("slam", SLAM, "shut");
        }

        private void pulse() {
            if (shown == null) return;
            ItemDisplay pulsing = shown;
            signs.resize(pulsing, PULSE_SIZE);
            later(10, () -> signs.resize(pulsing, SIGN_SIZE));
        }

        private void invite() {
            if (blue == null) blue = mark(ring(TelegraphStyle.BULWARK).onlyFor(player -> !waits(player)));
            if (grey == null) grey = mark(ring(TelegraphStyle.STEEL).onlyFor(StrixDictation.this::waits));
        }

        private Telegraph ring(TelegraphStyle style) {
            return Telegraph.circle(circle, CIRCLE).by(her.getBukkitLivingEntity()).aura().style(style);
        }

        private void dismiss() {
            if (blue != null) blue.close();
            if (grey != null) grey.close();
            forget();
        }

        /** Their marks are gone already. */
        private void forget() {
            blue = null;
            grey = null;
        }

        private void fill(int stood) {
            if (stood == 0) {
                if (filling != null) filling.close();
                filling = null;
            } else if (filling == null) {
                // It is closed before it is full, so that a wrong desk does not look like a right one.
                filling = mark(Telegraph.circle(circle, CIRCLE).by(her.getBukkitLivingEntity()).aura().style(TelegraphStyle.BULWARK).charge(StrixDictationOrder.STAND + 3));
            }
        }
    }

    private final StrixDictationSigns signs = new StrixDictationSigns();
    private final List<Desk> desks = new ArrayList<>();
    private final List<ItemDisplay> steps = new ArrayList<>();
    private final StrixDictationBooks books;
    /** What she reads. A sign belongs to its book, so where its desk is can change until they may answer. */
    private List<Sign> read = List.of();
    private @Nullable ItemDisplay large;
    private @Nullable StrixDictationOrder order;
    private int group = 1;
    private int answering;
    private boolean swapping;

    StrixDictation(@NotNull StrixBoss her) {
        super(her);
        for (int angle : StrixHalls.PLACES) desks.add(new Desk(angle));
        books = new StrixDictationBooks(desks.stream().map(desk -> desk.model).toList(), DESK_SIZE, SWAP_TICKS);
    }

    @Override
    protected @NotNull Component name() {
        return Component.translatable("aether.strix.dictation");
    }

    @Override
    protected @NotNull Component rule() {
        return Component.translatable("aether.strix.dictation.rule");
    }

    @Override
    protected @NotNull Component task(int round) {
        if (!isRunning() || order == null) return Component.translatable("aether.strix.dictation." + (swapping ? "swap" : hides(round) ? "listen_and_look" : "listen"));
        return Component.translatable("aether.strix.dictation." + (takesTurns() ? "turns" : "task"), progress());
    }

    /** The signs that they have found, with a gap for each that is missing. */
    private Component progress() {
        return StrixDictationSigns.line(read.subList(0, order == null ? 0 : order.done()), read.size());
    }

    @Override
    protected int time(int round) {
        group = size();
        return time(places());
    }

    /** What is left of the time after a group without mistakes is through is the same share for every group and every way. */
    private int time(List<Integer> places) {
        return (int) Math.round(StrixDictationPlan.needed(places, group) / settings().dictation().needed());
    }

    /** At which desks the signs are that she has read. */
    private List<Integer> places() {
        List<Sign> signs = desks.stream().map(desk -> desk.sign).toList();
        return read.stream().map(signs::indexOf).toList();
    }

    private boolean takesTurns() {
        return StrixDictationPlan.takesTurns(size());
    }

    private boolean waits(Player player) {
        return order != null && order.waits(player.getUniqueId());
    }

    // -- She reads

    @Override
    protected int prelude(int round) {
        return reading(round) + (round < LAST_ROUND ? 0 : SWAP_FIRST + StrixDictationPlan.SWAPS * SWAP_EVERY);
    }

    private int reading(int round) {
        return LEAD + read.size() * StrixDictationPlan.perSign(round) + TAIL;
    }

    @Override
    protected void begin(int round) {
        order = null;
        swapping = false;
        signs.clear();
        steps.clear();
        List<Sign> shuffled = new ArrayList<>(List.of(Sign.values()));
        Collections.shuffle(shuffled, random());
        for (int i = 0; i < desks.size(); i++) {
            Desk desk = desks.get(i);
            desk.shown = null;
            desk.sign = shuffled.get(i);
            desk.open();
        }
        play(BOOK_OPEN, 1.4f, 0.8f);
        List<Desk> places = new ArrayList<>(desks);
        Collections.shuffle(places, random());
        List<Desk> chosen = places.subList(0, StrixDictationPlan.length(round, size()));
        read = chosen.stream().map(desk -> desk.sign).toList();
        read(true);
        int perSign = StrixDictationPlan.perSign(round);
        for (int i = 0; i < chosen.size(); i++) {
            Desk desk = chosen.get(i);
            later(LEAD + i * perSign, () -> readAloud(desk, round, perSign - SIGN_GAP));
        }
        if (round == LAST_ROUND) later(reading(round), this::exchange);
    }

    private void readAloud(Desk desk, int round, int ticks) {
        if (isRunning()) return;
        large = signs.show(front(0), desk.sign, STEP_SIZE);
        ItemDisplay shown = large;
        later(1, () -> signs.resize(shown, READ_SIZE));
        later(ticks, () -> signs.remove(shown));
        tone(desk);
        // Only the first round shows where it is. Later they have to listen or to look for it.
        if (round == 0) desk.pulse();
    }

    private void tone(Desk desk) {
        play(desk.sign.tone(), 1.2f, desk.sign.pitch());
        play(desk.circle, desk.sign.tone(), 1.6f, desk.sign.pitch());
    }

    /** @param aside in blocks to the east */
    private Location front(double aside) {
        return middle().add(aside, READ_UP, -READ_NORTH);
    }

    // -- The books change places

    private void exchange() {
        if (isRunning()) return;
        swapping = true;
        read(false);
        shut();
        later(SLAM, () -> books.take(place -> prop("strix_lectern", place, DESK_SIZE)));
        List<StrixDictationPlan.Swap> swaps = StrixDictationPlan.swaps(desks.size(), random());
        for (int i = 0; i < swaps.size(); i++) {
            StrixDictationPlan.Swap swap = swaps.get(i);
            Desk first = desks.get(swap.first()), second = desks.get(swap.second());
            int at = SWAP_FIRST + i * SWAP_EVERY;
            later(at, () -> {
                books.swap(swap.first(), swap.second());
                play(first.circle, TAKES_OFF, 2, 0.8f);
                play(second.circle, TAKES_OFF, 2, 0.8f);
            });
            later(at + SWAP_TICKS, () -> {
                Sign sign = first.sign;
                first.sign = second.sign;
                second.sign = sign;
                play(first.circle, BOOK_SHUT, 1.6f, 1.1f);
                play(second.circle, BOOK_SHUT, 1.6f, 1.1f);
            });
        }
        int over = SWAP_FIRST + swaps.size() * SWAP_EVERY;
        for (int tick = SLAM; tick < over; tick++) later(tick + 1, books::tick);
        later(over - StrixDictationBooks.SETTLES, books::putBack);
        later(over, books::remove);
    }

    private void shut() {
        desks.forEach(Desk::shut);
        play(BOOK_SHUT, 1.5f, 0.7f);
    }

    // -- They repeat it

    @Override
    protected void start(int round) {
        read(false);
        signs.remove(large);
        swapping = false;
        answering = 0;
        if (hides(round) && desks.stream().anyMatch(desk -> desk.open)) shut();
        for (int i = 0; i < read.size(); i++) steps.add(signs.show(front((i - (read.size() - 1) / 2.0) * STEP_GAP), null, STEP_SIZE));
        order = new StrixDictationOrder(places(), standing());
        desks.forEach(Desk::invite);
    }

    private static boolean hides(int round) {
        return round > 0;
    }

    /** At which desk everybody stands who stands at one. */
    private Map<UUID, Integer> standing() {
        Map<UUID, Integer> standing = new LinkedHashMap<>();
        for (Player player : players()) {
            for (int i = 0; i < desks.size(); i++) if (away(player, desks.get(i).circle) <= INSIDE) standing.put(player.getUniqueId(), i);
        }
        return standing;
    }

    @Override
    protected void during(int round, int left) {
        if (order == null) return;
        answering++;
        if (size() < group) {
            // They have to walk more now, and somebody alone does everything.
            group = size();
            atLeast(time(order.left()));
        }
        StrixDictationOrder.Answer answer = order.tick(standing(), takesTurns());
        for (int i = 0; i < desks.size(); i++) desks.get(i).fill(order.stood(i));
        if (answer != null) {
            Desk desk = desks.get(answer.desk());
            if (answer.right()) right(desk);
            else wrong(desk, round);
        }
        if (!isRunning()) return;
        for (Player player : players()) if (waits(player)) tell(player, Component.translatable("aether.strix.dictation.wait", progress()), OmenBar.Mood.DONE);
        if (hides(round) && answering >= DROP_FIRST && (answering - DROP_FIRST) % DROP_EVERY == 0 && left > DROP_TICKS) drip();
    }

    private void right(Desk desk) {
        ItemDisplay step = steps.get(order.done() - 1);
        signs.change(step, desk.sign);
        signs.resize(step, PULSE_SIZE);
        later(10, () -> signs.resize(step, STEP_SIZE));
        desk.dismiss();
        desk.open();
        desk.pulse();
        flash(desk.circle, CIRCLE, TelegraphStyle.HOLY, true);
        tone(desk);
        play(RIGHT, 0.8f, 1);
        if (order.isComplete()) solve(desk.circle);
    }

    private void wrong(Desk desk, int round) {
        for (ItemDisplay step : steps) signs.change(step, null);
        for (Desk other : desks) {
            if (hides(round)) other.shut();
            other.invite();
        }
        flash(desk.circle, SPLASH, TelegraphStyle.PYRE, false);
        desk.circle.getWorld().spawnParticle(Particle.SQUID_INK, desk.circle.clone().add(0, 1, 0), 90, 1.1, 0.6, 1.1, 0.12);
        play(desk.circle, INK, 1.8f, 0.7f);
        play(WRONG, 1.4f, 0.6f);
        for (Player player : players()) if (away(player, desk.circle) <= SPLASH + SHOULDER) her.hurt(player, settings().dictation().splashDamage(), 0.5);
    }

    /** A single beat on the ground for something that has already happened. */
    private void flash(Location place, double radius, TelegraphStyle style, boolean friendly) {
        Telegraph flash = Telegraph.circle(place, radius).by(her.getBukkitLivingEntity()).style(style).strike(12);
        mark(friendly ? flash.aura() : flash);
    }

    // -- Ink

    /** Falls on half of the group at once. */
    private void drip() {
        List<Player> targets = new ArrayList<>(players());
        Collections.shuffle(targets, random());
        for (Player target : targets.subList(0, (targets.size() + 1) / 2)) {
            Location place = target.getLocation();
            place.setY(middle().getY());
            place.setRotation(0, 0);
            play(place, DRIP, 2, 0.6f);
            BlockDisplay[] drop = new BlockDisplay[1];
            later(DROP_TICKS - DROP_FALLS - 1, () -> drop[0] = signs.drop(place.clone().add(0, DROP_FROM, 0), DROP_FALLS));
            later(DROP_TICKS - DROP_FALLS, () -> drop[0].teleport(place));
            blasts.strike(her.getBukkitLivingEntity(), Blasts.Area.circle(place, DROP), DROP_TICKS, TelegraphVolume.NONE, hit -> {
                signs.remove(drop[0]);
                place.getWorld().spawnParticle(Particle.SQUID_INK, place.clone().add(0, 0.4, 0), 70, 1.3, 0.2, 1.3, 0.08);
                play(place, INK, 1.4f, 1);
                hit.forEach(player -> her.hurt(player, settings().dictation().dropDamage(), 0.3));
            });
        }
    }

    /** A wave of ink that runs from the middle to the wall in the moment in which it hurts. */
    @Override
    protected int punish(int round) {
        int ticks = super.punish(round);
        later(DodgeCue.TICKS - WAVE_TICKS, () -> play(WAVE, 1.6f, 0.6f));
        for (int i = 0; i <= WAVE_TICKS; i++) {
            double radius = StrixHalls.RADIUS * i / WAVE_TICKS;
            later(DodgeCue.TICKS - WAVE_TICKS + i, () -> {
                for (int angle = 0; angle < 360; angle += 12) {
                    Location place = StrixHalls.at(middle(), angle, radius).add(0, 0.5, 0);
                    place.getWorld().spawnParticle(Particle.SQUID_INK, place, 2, 0.4, 0.4, 0.4, 0.02);
                }
            });
        }
        return ticks;
    }

    // -- What is left of a round

    /** The signs stay until the next round, so that everybody sees how far they have come. */
    @Override
    protected void clear(int round) {
        read(false);
        signs.stopInk();
        books.putBack();
        books.remove();
        swapping = false;
        for (Desk desk : desks) {
            desk.forget();
            desk.filling = null;
        }
    }

    @Override
    protected void onClose() {
        super.onClose();
        signs.clear();
    }
}
