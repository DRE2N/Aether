package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.boss.StrixDictationSigns.Sign;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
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
import java.util.List;
import java.util.stream.IntStream;

/**
 * The trial of the library. Six desks carry a sign each. She reads some of the signs aloud, and then the players have to
 * step in front of these desks in the same order. In the first round the signs stay where they are. Later the books slam
 * shut after she has read, and in the last round ink falls from the ceiling as well.
 */
final class StrixDictation extends StrixTrial {

    /** Signs in the first round. Every further one has one more, and a group that is not complete has one less. */
    private static final int SIGNS = 3;
    private static final int FULL_GROUP = 4;

    private static final double DESK_SIZE = 1.25;
    /** The circle lies in front of the desk, on the side of the middle. */
    private static final double CIRCLE_AHEAD = 2.2;
    static final double CIRCLE = 2;
    /** Whoever touches the edge stands inside. */
    private static final double SHOULDER = 0.3;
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
    private static final int PER_SIGN = 24;
    private static final int SIGN_TICKS = 20;
    private static final int TAIL = 10;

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

    private final class Desk {
        private final Location circle;
        private final Location above;
        private final @Nullable StrixProp model;
        private Sign sign = Sign.HEART;
        private boolean open = true;
        private @Nullable ItemDisplay shown;
        private @Nullable Telegraph blue;
        private @Nullable Telegraph filling;

        private Desk(int angle) {
            Location place = StrixHalls.at(middle(), angle, StrixHalls.PLACE_RADIUS);
            circle = StrixHalls.at(middle(), angle, StrixHalls.PLACE_RADIUS - CIRCLE_AHEAD);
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
            if (blue == null) blue = here(circle, CIRCLE);
        }

        private void dismiss() {
            if (blue != null) blue.close();
            blue = null;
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

        private boolean isOccupied() {
            return players().stream().anyMatch(player -> away(player, circle) <= CIRCLE + SHOULDER);
        }
    }

    private final StrixDictationSigns signs = new StrixDictationSigns();
    private final List<Desk> desks = new ArrayList<>();
    private final List<ItemDisplay> steps = new ArrayList<>();
    private List<Integer> read = List.of();
    private @Nullable ItemDisplay large;
    private @Nullable StrixDictationOrder order;
    private int group = FULL_GROUP;

    StrixDictation(@NotNull StrixBoss her) {
        super(her);
        for (int angle : StrixHalls.PLACES) desks.add(new Desk(angle));
    }

    /** How many signs she reads. */
    static int length(int round, int group) {
        return SIGNS + round - (group < FULL_GROUP ? 1 : 0);
    }

    /** @param aloneMore ticks that somebody alone gets on top. For two or three players it is less. */
    static int time(int round, int group, int first, int more, int aloneMore) {
        int missing = Math.clamp(FULL_GROUP - group, 0, FULL_GROUP - 1);
        return first + round * more + aloneMore * missing / (FULL_GROUP - 1);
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
        if (!isRunning() || order == null) return Component.translatable("aether.strix.dictation." + (hides(round) ? "listen_and_look" : "listen"));
        return Component.translatable("aether.strix.dictation.task", StrixDictationSigns.line(found(), read.size()));
    }

    private List<Sign> found() {
        return read.subList(0, order == null ? 0 : order.done()).stream().map(desk -> desks.get(desk).sign).toList();
    }

    @Override
    protected int time(int round) {
        return time(round, group, settings().dictation().firstTicks(), settings().dictation().moreTicks(), settings().dictation().aloneMoreTicks());
    }

    // -- She reads

    @Override
    protected int prelude(int round) {
        return LEAD + read.size() * PER_SIGN + TAIL;
    }

    @Override
    protected void begin(int round) {
        group = size();
        order = null;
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
        List<Integer> places = new ArrayList<>(IntStream.range(0, desks.size()).boxed().toList());
        Collections.shuffle(places, random());
        read = List.copyOf(places.subList(0, length(round, group)));
        read(true);
        for (int i = 0; i < read.size(); i++) {
            Desk desk = desks.get(read.get(i));
            later(LEAD + i * PER_SIGN, () -> readAloud(desk, round));
        }
    }

    private void readAloud(Desk desk, int round) {
        if (isRunning()) return;
        large = signs.show(front(0), desk.sign, STEP_SIZE);
        ItemDisplay shown = large;
        later(1, () -> signs.resize(shown, READ_SIZE));
        later(SIGN_TICKS, () -> signs.remove(shown));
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

    // -- They repeat it

    @Override
    protected void start(int round) {
        read(false);
        signs.remove(large);
        for (Desk desk : desks) {
            if (hides(round)) desk.shut();
            else desk.open();
            desk.invite();
        }
        if (hides(round)) play(BOOK_SHUT, 1.5f, 0.7f);
        for (int i = 0; i < read.size(); i++) steps.add(signs.show(front((i - (read.size() - 1) / 2.0) * STEP_GAP), null, STEP_SIZE));
        order = new StrixDictationOrder(read, occupied());
    }

    private static boolean hides(int round) {
        return round > 0;
    }

    private boolean[] occupied() {
        boolean[] occupied = new boolean[desks.size()];
        for (int i = 0; i < occupied.length; i++) occupied[i] = desks.get(i).isOccupied();
        return occupied;
    }

    @Override
    protected void during(int round, int left) {
        if (order == null) return;
        StrixDictationOrder.Answer answer = order.tick(occupied());
        for (int i = 0; i < desks.size(); i++) desks.get(i).fill(order.stood(i));
        if (answer != null) {
            Desk desk = desks.get(answer.desk());
            if (answer.right()) right(desk);
            else wrong(desk, round);
        }
        if (!isRunning() || round < 2) return;
        int age = time(round) - left;
        if (age >= DROP_FIRST && (age - DROP_FIRST) % DROP_EVERY == 0 && left > DROP_TICKS) drip();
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
        for (Desk desk : desks) {
            desk.blue = null;
            desk.filling = null;
        }
    }

    @Override
    protected void onClose() {
        super.onClose();
        signs.clear();
    }
}
