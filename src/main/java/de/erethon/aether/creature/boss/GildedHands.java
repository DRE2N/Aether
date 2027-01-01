package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.BlowWarnings;
import de.erethon.aether.combat.HelperStats;
import de.erethon.aether.creature.boss.GildedMoves.Attack;
import de.erethon.aether.creature.boss.GildedMoves.HandMove;
import de.erethon.aether.creature.boss.GildedMoves.Side;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static de.erethon.aether.creature.boss.GildedMoves.*;

/**
 * Leads the two great hands of the {@link GildedBoss} on golden threads. In the air one of them hunts a player and can be
 * lured onto a crystal. On the ground they strike anywhere in the hall and get stuck, and whoever strikes them then wears
 * down their threads.
 */
final class GildedHands {

    private static final Key PULL = Key.key("item.crossbow.loading_middle");
    private static final Key SNAP = Key.key("item.crossbow.shoot");
    private static final Key SHATTER = Key.key("block.glass.break");
    private static final Key SWING = Key.key("item.mace.smash_air");
    private static final Key CLANG = Key.key("block.anvil.land");
    private static final Key BELL = Key.key("block.bell.use");
    private static final Key WAVE = Key.key("entity.blaze.shoot");

    /** Where they are when they have nothing to do, in blocks to his side. */
    private static final double BESIDE = 4;
    private static final double DRIFT = 0.9;
    /** Ticks in which they get to their target, however far away it is. */
    private static final int GLIDE = 10;
    /** Blocks per tick with which they follow it after that. */
    private static final double FOLLOW = 0.7;
    private static final float TURNS = 18;
    private static final double SLACK = 0.7;
    private static final double REACH_UP = 3;
    private static final int SWING_AHEAD = 3;

    /** The share of his health that he loses until a thread snaps, which takes a group about five seconds. */
    private static final double THREAD_SHARE = 0.0064;

    private static final double HAMMER_RADIUS = 3;
    private static final double HAMMER_DAMAGE = 0.45;
    /** The share of its health that a crystal loses below the hammer. */
    private static final double HAMMER_CRACKS = 0.35;
    static final int HAMMER_GAP = 12;
    private static final double FIST_RADIUS = 3;
    private static final double FIST_DAMAGE = 0.45;
    static final int FIST_GAP = 18;
    /** How often a fist goes for whoever is farthest away from him. */
    private static final double FAR_FIRST = 0.65;
    private static final double SWEEP_DAMAGE = 0.35;
    /** Together they carry somebody about 6 blocks along. */
    private static final double SWEEP_PUSH = 0.9;
    private static final double SWEEP_LIFT = 0.35;
    private static final double CLAP_FROM = 9;
    private static final double CLAP_CLOSED = 0.6;
    private static final double CLAP_LENGTH = 18;
    private static final double CLAP_WIDTH = 4;
    private static final double CLAP_DAMAGE = 0.6;
    /** Ticks before the clap in which they close. */
    private static final int CLAP_CLOSES = 6;
    private static final double WAVE_WIDTH = 4;
    private static final int WAVE_TICKS = 20;
    private static final double WAVE_DAMAGE = 0.35;
    private static final double SLAM_BESIDE = 2.6;
    private static final double SLAM_RADIUS = 4.5;
    private static final double SLAM_DAMAGE = 0.4;
    private static final double SLAM_CLOSE = 5;
    private static final double GRAB_RADIUS = 2;
    private static final double GRAB_DAMAGE = 0.1;
    private static final int THREE_TOGETHER = 20;
    private static final int THREE_CLANG = 12;
    private static final double THREE_AHEAD = 2;
    private static final double PUSH = 0.6;
    private static final double LIFT = 0.25;
    /** How long they lie there after his death. */
    private static final int LEAVE_TICKS = 60;

    /** @param side the hand that strikes, or strikes first */
    private record Plan(Attack attack, Side side) {
    }

    /** What a player reads while a hand is after them. */
    record Threat(String text, int until, int ticks) {
    }

    /** Whoever a hand is after. If they fall it looks for somebody else. */
    private static final class Prey {
        private Player player;

        private Prey(Player player) {
            this.player = player;
        }
    }

    /** Both hands close on the same line, which only one of them moves. */
    private static final class Clap {
        private final Prey prey;
        private Vector across = new Vector(1, 0, 0);
        private @Nullable Location middle;
        private @Nullable Telegraph mark;

        private Clap(Prey prey) {
            this.prey = prey;
        }
    }

    private final GildedBoss him;
    private final BlowWarnings warnings;
    private final Map<Side, GildedHand> hands = new EnumMap<>(Side.class);
    private final List<Telegraph> marks = new ArrayList<>();
    private final Map<UUID, Threat> threats = new HashMap<>();
    /** When the hammer went for a player for the last time, counted in hammers. */
    private final Map<UUID, Integer> hunted = new HashMap<>();
    /** Hands that strike next. */
    private final Set<Side> tense = EnumSet.noneOf(Side.class);
    private int hammers;
    private @Nullable Plan plan;
    private @Nullable Attack last;
    private Side lastSide = Side.LEFT;
    private boolean grabbed;
    private boolean combined;
    private double wrist;

    GildedHands(@NotNull GildedBoss him, @NotNull BlowWarnings warnings) {
        this.him = him;
        this.warnings = warnings;
    }

    // -- Coming and going

    void summon() {
        clear();
        for (Side side : Side.values()) {
            GildedHand hand = him.helper(side.creature(), GildedHand.class, restOf(side), new HelperStats(1, 1, 1));
            if (hand == null) continue;
            hand.belongsTo(this, side, newThread());
            hand.face(him.facing(), 360);
            hands.put(side, hand);
        }
    }

    private Tether newThread() {
        Tether thread = him.thread(Tether.gold());
        // It has to hang somewhere in its first tick, or it counts as gone.
        Location place = him.getBukkitEntity().getLocation().add(0, wrist, 0);
        thread.hold(place, place, 0, false);
        return thread;
    }

    void clear() {
        calm();
        for (GildedHand hand : List.copyOf(hands.values())) if (!hand.isRemoved()) hand.remove(Entity.RemovalReason.DISCARDED);
        hands.clear();
        hunted.clear();
        hammers = 0;
    }

    /** They fall with him. */
    void leave() {
        calm();
        hands.values().forEach(hand -> hand.leave(LEAVE_TICKS));
        hands.clear();
    }

    boolean isOver() {
        return him.isRemoved();
    }

    boolean owns(org.bukkit.entity.Entity entity) {
        return hands.values().stream().anyMatch(hand -> hand.getUUID().equals(entity.getUniqueId()));
    }

    /** No blow lands any more. What they only show goes on. */
    void calm() {
        marks.forEach(Telegraph::close);
        marks.clear();
        threats.clear();
        tense.clear();
        plan = null;
        for (GildedHand hand : hands.values()) if (hand.isStriking()) hand.rest();
    }

    // -- What both do together

    void rise() {
        both(HAND_RISE, "hover");
    }

    void stagger() {
        both(HAND_STAGGER, "idle");
    }

    /** They fight on the ground now. */
    void land() {
        grabbed = false;
        combined = false;
        plan = null;
        last = null;
        tense.clear();
        hands.values().forEach(hand -> hand.restsIn("idle"));
    }

    /** They go back into the air with him, and the gold spins their threads anew. */
    void lift() {
        calm();
        for (GildedHand hand : hands.values()) {
            boolean lay = hand.isCut();
            if (lay) hand.mend(newThread());
            hand.renew();
            hand.restsIn("hover");
            HandMove move = lay ? HAND_MEND : HAND_LIFT;
            hand.begin(move, 4, frame -> home(hand, move, frame));
        }
    }

    void recoil() {
        for (GildedHand hand : hands.values()) if (!hand.isCut()) hand.begin(HAND_RECOIL, 2, frame -> toRest(hand));
    }

    /** They show which spell comes, as far as they are not busy with something else. A hammer may still be on its way back. */
    void sign(@NotNull String spell) {
        for (GildedHand hand : hands.values()) if (hand.isFree() || hand.isReturning()) hand.begin(HandMove.sign(spell), 4, frame -> toRest(hand));
    }

    private void both(HandMove move, String rest) {
        for (GildedHand hand : hands.values()) {
            hand.restsIn(rest);
            hand.begin(move, 0, frame -> toRest(hand));
        }
    }

    void toRest(@NotNull GildedHand hand) {
        hand.follow(restOf(hand.side()), DRIFT);
        hand.face(him.facing(), TURNS);
    }

    /** After a blow it is back at his side when its animation ends. */
    private void home(GildedHand hand, HandMove move, int frame) {
        hand.glide(restOf(hand.side()), move.ticks() - frame);
        hand.face(him.facing(), TURNS);
    }

    private Location restOf(Side side) {
        return beside(side, BESIDE, 0);
    }

    private Location beside(Side side, double aside, double ahead) {
        Vector front = him.facing();
        return floor(him.getBukkitEntity().getLocation().add(right(front).multiply(side.sign() * aside)).add(front.multiply(ahead)));
    }

    private Location floor(Location place) {
        place.setY(him.home().getY());
        return place;
    }

    // -- Every tick

    /** @param ground whether he fights on the ground and can plan his next blow */
    void tick(boolean ground, double wristHeight) {
        marks.removeIf(Telegraph::isOver);
        threats.values().removeIf(threat -> threat.until <= him.tickCount);
        wrist += (wristHeight - wrist) * 0.2;
        if (ground && plan == null && !him.isAttacking()) plan(him.groundLeft());
        for (GildedHand hand : hands.values()) {
            if (hand.isCut() || hand.isRemoved() || hand.thread() == null) continue;
            boolean pulled = tense.contains(hand.side()) || hand.threatens();
            Location from = him.getBukkitEntity().getLocation().add(right(him.facing()).multiply(hand.side().sign() * 1.1 * him.size()))
                    .add(him.facing().multiply(0.9 * him.size())).add(0, wrist, 0);
            hand.thread().hold(from, hand.place().add(0, hand.palm(), 0), pulled ? 0 : SLACK, pulled);
        }
    }

    boolean areFree() {
        return hands.values().stream().allMatch(hand -> hand.isCut() || hand.isFree());
    }

    private boolean isUp(Side side) {
        GildedHand hand = hands.get(side);
        return hand != null && !hand.isCut() && !hand.isRemoved();
    }

    private boolean isFree(Side side) {
        return isUp(side) && hands.get(side).isFree();
    }

    private boolean areBothUp() {
        return isUp(Side.RIGHT) && isUp(Side.LEFT);
    }

    @Nullable Threat threat(@NotNull Player player) {
        return threats.get(player.getUniqueId());
    }

    private void threaten(Player player, String text, int ticks) {
        threats.put(player.getUniqueId(), new Threat(text, him.tickCount + ticks, ticks));
    }

    /** How much of the thread is left at the hand that is stuck, or below 0 if none is. */
    double stuck() {
        return hands.values().stream().filter(GildedHand::isOpen).mapToDouble(hand -> 1 - hand.wear()).min().orElse(-1);
    }

    // -- In the air

    /**
     * @param spared players who already have something to carry
     * @return whether a hand is on its way
     */
    boolean hammer(int round, @NotNull Collection<Player> spared) {
        Player first = nextHunted(spared);
        if (first == null || !isUp(Side.LEFT)) return false;
        hammer(Side.LEFT, new Prey(first));
        if (hammersIn(round) < 2) return true;
        if (sameTarget(round)) {
            him.later(HAMMER_GAP, () -> hammer(Side.RIGHT, new Prey(first)));
            return true;
        }
        List<Player> taken = new ArrayList<>(spared);
        taken.add(first);
        Player second = nextHunted(taken);
        if (second != null) hammer(Side.RIGHT, new Prey(second));
        return true;
    }

    private @Nullable Player nextHunted(Collection<Player> spared) {
        Player next = nextInTurn(him.players().stream().filter(player -> !spared.contains(player)).toList(), player -> hunted.getOrDefault(player.getUniqueId(), 0));
        if (next != null) hunted.put(next.getUniqueId(), ++hammers);
        return next;
    }

    private void hammer(Side side, Prey prey) {
        if (!isUp(side)) return;
        GildedHand hand = hands.get(side);
        threaten(prey.player, "aether.gilded.hunted.air", HAMMER.lands());
        Telegraph[] mark = {null};
        hand.begin(HAMMER, 4, frame -> {
            hunt(hand, prey, frame, 0, HAMMER.follows());
            mark[0] = markBelow(hand, mark[0], frame, GLIDE, HAMMER.lands(), HAMMER_RADIUS, true);
            if (frame == HAMMER.lands()) {
                pound(hand, HAMMER_RADIUS, HAMMER_DAMAGE);
                him.crackCrystals(hand.place(), HAMMER_RADIUS, HAMMER_CRACKS);
            }
            if (frame >= HAMMER.back()) home(hand, HAMMER, frame);
        });
    }

    // -- On the ground

    private void plan(int left) {
        int crowd = (int) him.players().stream().filter(player -> away(player, him.getBukkitEntity().getLocation()) <= SLAM_CLOSE).count();
        int up = (int) hands.values().stream().filter(hand -> isUp(hand.side())).count();
        if (up == 0 || left <= 0) return;
        Attack next = Attack.next(him.round(), up, crowd, left, grabbed, combined, last, ThreadLocalRandom.current());
        plan(new Plan(next, sideFor(next)));
    }

    /** They take turns, so that he can go on while the other one is stuck. The three blows always come in the same order. */
    private Side sideFor(Attack attack) {
        return attack == Attack.THREE ? Side.RIGHT : isUp(lastSide.other()) ? lastSide.other() : lastSide;
    }

    private void plan(Plan next) {
        plan = next;
        tense.clear();
        tense.addAll(needed(next));
        tense.forEach(side -> play(hands.get(side).place(), PULL, 1.6f, 0.6f));
    }

    private Set<Side> needed(Plan of) {
        return of.attack.needsBoth() || of.attack == Attack.FIST && isDouble() ? EnumSet.allOf(Side.class) : EnumSet.of(of.side);
    }

    /** Those that have to be free before he begins. The second fist comes later, and its hand is back by then. */
    private Set<Side> first(Plan of) {
        return of.attack.needsBoth() ? EnumSet.allOf(Side.class) : EnumSet.of(of.side);
    }

    /** From the second round on another player gets the other fist. */
    private boolean isDouble() {
        return fistsIn(him.round()) > 1 && areBothUp() && him.players().size() > 1;
    }

    /** @return what he does himself while his hands strike, or null as long as those that strike are not ready */
    @Nullable String next() {
        if (plan == null || him.groundLeft() <= 0) return null;
        // Whoever was close to him can be gone by now.
        if (plan.attack == Attack.SLAM && him.players().stream().filter(player -> away(player, him.getBukkitEntity().getLocation()) <= SLAM_CLOSE).count() < CROWD_SIZE) {
            plan(him.groundLeft());
        }
        return plan != null && first(plan).stream().allMatch(this::isFree) ? plan.attack.body(plan.side) : null;
    }

    /** He has begun with one of his moves, and the hands follow if it is the one that is planned. */
    void launch(@NotNull String body) {
        if (plan == null || !plan.attack.body(plan.side).equals(body)) return;
        Plan now = plan;
        plan = null;
        last = now.attack;
        lastSide = now.side;
        Set<Side> needed = needed(now);
        tense.clear();
        if (him.players().isEmpty() || !needed.stream().allMatch(this::isUp)) return;
        switch (now.attack) {
            case FIST -> {
                Player first = far(List.of());
                fist(now.side, first);
                if (needed.size() < 2) return;
                Side other = now.side.other();
                // The first one is back earlier, so it is the one that goes on.
                lastSide = other;
                tense.add(other);
                him.later(FIST_GAP, () -> {
                    tense.remove(other);
                    Player second = far(List.of(first));
                    if (second != null && isFree(other)) fist(other, second);
                });
            }
            case SWEEP -> sweep(now.side);
            case CLAP -> clap();
            case SLAM -> slam();
            case GRAB -> grab(now.side);
            case THREE -> three();
        }
    }

    /** Mostly whoever is farthest away from him, because nobody else reaches them. */
    private @Nullable Player far(List<Player> spared) {
        List<Player> possible = him.players().stream().filter(player -> !spared.contains(player)).toList();
        if (possible.isEmpty()) return null;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (random.nextDouble() >= FAR_FIRST) return possible.get(random.nextInt(possible.size()));
        return possible.stream().max(Comparator.comparingDouble(player -> away(player, him.getBukkitEntity().getLocation()))).orElseThrow();
    }

    private void fist(Side side, Player player) {
        GildedHand hand = hands.get(side);
        Prey prey = new Prey(player);
        threaten(player, "aether.gilded.hunted.ground", FIST.lands());
        Telegraph[] mark = {null};
        hand.begin(FIST, 4, frame -> {
            hunt(hand, prey, frame, 0, FIST.follows());
            mark[0] = markBelow(hand, mark[0], frame, GLIDE, FIST.lands(), FIST_RADIUS, false);
            if (frame == FIST.lands()) pound(hand, FIST_RADIUS, FIST_DAMAGE);
            if (frame >= FIST.back()) home(hand, FIST, frame);
        });
    }

    /** It goes around him from its own side to the other and takes along whoever it meets. */
    private void sweep(Side side) {
        GildedHand hand = hands.get(side);
        Location middle = floor(him.getBukkitEntity().getLocation());
        Vector front = him.facing(), aside = right(front).multiply(side.sign());
        Set<UUID> met = new HashSet<>();
        hand.begin(SWEEP, 4, frame -> {
            double part = sweepPart(frame), angle = Math.toRadians(sweepAngle(part));
            Vector way = front.clone().multiply(Math.sin(angle)).subtract(aside.clone().multiply(Math.cos(angle)));
            if (frame < SWEEP.back()) {
                Location goal = middle.clone().add(front.clone().multiply(Math.cos(angle) * SWEEP_RADIUS)).add(aside.clone().multiply(Math.sin(angle) * SWEEP_RADIUS));
                hand.glide(goal, frame < SWEEP_LAID ? SWEEP_LAID - frame : 1);
                hand.face(way, frame < SWEEP.follows() ? TURNS : 360);
            } else home(hand, SWEEP, frame);
            if (frame == 2) mark(Telegraph.cone(middle, SWEEP_OUTER, SWEEP_DEGREES, front).inner(SWEEP_INNER), SWEEP.follows() - frame, false);
            if (frame == SWEEP.follows()) play(hand.place(), SWING, 2, 0.7f);
            if (frame <= SWEEP.follows() || frame > SWEEP.lands()) return;
            double before = sweepPart(frame - 1);
            for (Player player : him.players()) {
                Vector there = player.getLocation().toVector().subtract(middle.toVector());
                if (Math.abs(there.getY()) > REACH_UP || !sweeps(there.dot(front), there.dot(aside), before, part) || !met.add(player.getUniqueId())) continue;
                blow(player, SWEEP_DAMAGE, way.clone().multiply(SWEEP_PUSH).setY(SWEEP_LIFT));
            }
        });
    }

    private void clap() {
        Player player = far(List.of());
        threaten(player, "aether.gilded.hunted.clap", CLAP.lands());
        Clap clap = new Clap(new Prey(player));
        for (Side side : Side.values()) {
            GildedHand hand = hands.get(side);
            hand.begin(CLAP, 4, frame -> {
                clap(hand, clap, frame, 0, CLAP.follows(), CLAP.lands());
                if (frame >= CLAP.back()) home(hand, CLAP, frame);
            });
        }
    }

    /** @param from in that frame they begin to line up on both sides of their prey */
    private void clap(GildedHand hand, Clap clap, int frame, int from, int until, int lands) {
        if (frame < from || frame > lands) return;
        boolean leads = hand.side() == Side.RIGHT;
        if (clap.middle == null) {
            clap.middle = goal(hand, clap.prey);
            clap.across = across(him.home(), clap.middle, right(him.facing()));
        } else if (leads && frame < until) {
            Vector way = goal(hand, clap.prey).toVector().subtract(clap.middle.toVector());
            clap.middle.add(way.length() > FOLLOW ? way.normalize().multiply(FOLLOW) : way);
        }
        Vector out = clap.across.clone().multiply(hand.side().sign());
        if (frame < lands - CLAP_CLOSES) hand.glide(clap.middle.clone().add(out.clone().multiply(CLAP_FROM)), from + GLIDE - frame);
        else if (frame < lands) hand.glide(clap.middle.clone().add(out.clone().multiply(CLAP_CLOSED)), lands - frame);
        hand.face(out.multiply(-1), TURNS * 2);
        if (!leads) return;
        if (frame == Math.max(from, lands - BlowMarks.AHEAD)) {
            clap.mark = mark(Telegraph.rectangle(clap.middle, CLAP_WIDTH, CLAP_LENGTH, clap.across), lands - frame, true);
        } else if (clap.mark != null && frame < until) clap.mark.move(clap.middle);
        if (frame == lands - SWING_AHEAD) play(clap.middle, SWING, 2, 0.8f);
        if (frame != lands) return;
        him.thud(clap.middle);
        Blasts.Area lane = Blasts.Area.across(clap.middle, clap.across, CLAP_LENGTH, CLAP_WIDTH);
        for (Player player : him.players()) if (lane.hits(player)) blow(player, CLAP_DAMAGE, push(player, clap.middle));
        wave(clap.middle, right(clap.across));
    }

    /** First out of the lane, and then back into it. */
    private void wave(Location middle, Vector way) {
        for (int side = -1; side <= 1; side += 2) {
            Vector out = way.clone().multiply(side);
            Location start = middle.clone().add(out.clone().multiply(CLAP_WIDTH / 2));
            him.strike(Blasts.Area.lane(start, out, toWall(him.home(), start, out), WAVE_WIDTH), WAVE_TICKS, TelegraphVolume.WAVE, WAVE_DAMAGE, WAVE);
        }
    }

    private void slam() {
        for (Side side : Side.values()) {
            GildedHand hand = hands.get(side);
            hand.begin(SLAM, 4, frame -> {
                if (frame < SLAM.back()) {
                    hand.glide(beside(side, SLAM_BESIDE, 0), GLIDE - frame);
                    hand.face(him.facing(), TURNS);
                } else home(hand, SLAM, frame);
                if (side != Side.RIGHT) return;
                Location middle = floor(him.getBukkitEntity().getLocation());
                if (frame == 2) mark(Telegraph.circle(middle, SLAM_RADIUS), SLAM.lands() - frame, false);
                if (frame == SLAM.lands() - SWING_AHEAD) play(middle, SWING, 2, 0.8f);
                if (frame != SLAM.lands()) return;
                him.thud(middle);
                burst(middle, SLAM_RADIUS);
                for (Player player : within(middle, SLAM_RADIUS)) blow(player, SLAM_DAMAGE, push(player, middle));
            });
        }
    }

    private void grab(Side side) {
        grabbed = true;
        GildedHand hand = hands.get(side);
        Player player = far(List.of());
        Prey prey = new Prey(player);
        threaten(player, "aether.gilded.hunted.grab", GRAB.lands());
        Telegraph[] mark = {null};
        hand.begin(GRAB, 4, frame -> {
            hunt(hand, prey, frame, 0, GRAB.follows());
            mark[0] = markBelow(hand, mark[0], frame, GLIDE, GRAB.lands(), GRAB_RADIUS, false);
            if (frame > GRAB.back()) home(hand, GRAB, frame);
            if (frame != GRAB.lands()) return;
            Location place = hand.place();
            Player caught = within(place, GRAB_RADIUS).stream().min(Comparator.comparingDouble(other -> away(other, place))).orElse(null);
            // Whoever rolls away in the right moment slips through its fingers.
            if (caught == null || !him.nip(caught, GRAB_DAMAGE) || caught.isDead() || !caught.isValid() || !isUp(side.other())) return;
            hold(hand, hands.get(side.other()), caught, place);
        });
    }

    private void hold(GildedHand hand, GildedHand other, Player caught, Location place) {
        hand.begin(GRIP, 2, frame -> {
            if (frame > GRIP.back()) home(hand, GRIP, frame);
        });
        other.begin(CRUSH, 4, frame -> {
            if (frame < CRUSH.follows()) other.glide(place, CRUSH.follows() - frame);
            if (frame > CRUSH.back()) home(other, CRUSH, frame);
        });
        him.hold(caught, place);
    }

    /** Fist, fist and clap, always on the same player. */
    private void three() {
        combined = true;
        Player player = far(List.of());
        threaten(player, "aether.gilded.hunted.ground", THREE_FIRST.pounds());
        play(him.getBukkitEntity().getLocation(), BELL, 2.5f, 0.6f);
        Prey prey = new Prey(player);
        Clap clap = new Clap(prey);
        three(Side.RIGHT, THREE_FIRST, prey, clap);
        three(Side.LEFT, THREE_SECOND, prey, clap);
    }

    private void three(Side side, ThreeMove move, Prey prey, Clap clap) {
        GildedHand hand = hands.get(side);
        Telegraph[] mark = {null};
        hand.begin(move.hand(), 4, frame -> {
            if (frame < THREE_TOGETHER) {
                hand.glide(beside(side, CLAP_CLOSED, THREE_AHEAD), THREE_CLANG - frame);
                hand.face(right(him.facing()).multiply(-side.sign()), TURNS * 2);
                if (frame == THREE_CLANG && side == Side.RIGHT) play(hand.place(), CLANG, 2, 0.6f);
            } else if (frame < move.huntsFrom()) toRest(hand);
            hunt(hand, prey, frame, move.huntsFrom(), move.huntsUntil());
            mark[0] = markBelow(hand, mark[0], frame, move.huntsFrom() + GLIDE, move.pounds(), FIST_RADIUS, false);
            if (frame == move.pounds()) {
                pound(hand, FIST_RADIUS, FIST_DAMAGE);
                if (side == Side.LEFT) threaten(prey.player, "aether.gilded.hunted.clap", move.hand().lands() - frame);
            }
            clap(hand, clap, frame, move.linesUpFrom(), THREE_LINED_UP, move.hand().lands());
            if (frame >= move.hand().back()) home(hand, move.hand(), frame);
        });
    }

    // -- What the blows have in common

    /** It gets above its prey at once and stays there, until it commits itself. */
    private void hunt(GildedHand hand, Prey prey, int frame, int from, int until) {
        if (frame < from || frame >= until) return;
        Location goal = goal(hand, prey);
        if (frame < from + GLIDE) hand.glide(goal, from + GLIDE - frame);
        else hand.follow(goal, FOLLOW);
        hand.face(goal.toVector().subtract(him.getBukkitEntity().getLocation().toVector()), TURNS);
    }

    private Location goal(GildedHand hand, Prey prey) {
        List<Player> players = him.players();
        if (!players.contains(prey.player) || !prey.player.isValid()) {
            Location here = hand.place();
            Player next = players.stream().min(Comparator.comparingDouble(player -> away(player, here))).orElse(null);
            if (next == null) return here;
            prey.player = next;
        }
        return floor(prey.player.getLocation());
    }

    /** From the moment in which the hand has arrived the mark goes wherever it goes. */
    private @Nullable Telegraph markBelow(GildedHand hand, @Nullable Telegraph mark, int frame, int from, int lands, double radius, boolean charged) {
        if (mark != null) {
            if (frame < lands) mark.move(hand.place());
            return mark;
        }
        return frame >= from && frame < lands ? mark(Telegraph.circle(hand.place(), radius), lands - frame, charged) : null;
    }

    /** Like {@link BlowMarks}: only the blows that he charges, unless his creature says otherwise. */
    private @Nullable Telegraph mark(Telegraph shape, int ticks, boolean charged) {
        if (warnings == BlowWarnings.NONE || warnings == BlowWarnings.CHARGED && !charged) return null;
        marks.add(shape.by(him.getBukkitLivingEntity()).onlyFor(him::showsMarksTo).style(TelegraphStyle.STEEL).charge(ticks).show());
        return shape;
    }

    private void pound(GildedHand hand, double radius, double damage) {
        Location place = hand.place();
        him.thud(place);
        burst(place, radius);
        for (Player player : within(place, radius)) blow(player, damage, push(player, place));
    }

    private void burst(Location place, double radius) {
        Telegraph.circle(place, radius).by(him.getBukkitLivingEntity()).onlyFor(him::showsMarksTo).style(TelegraphStyle.QUAKE).strike(8).show();
    }

    private List<Player> within(Location place, double radius) {
        Strike circle = Strike.circle(0, radius, 0, 0);
        return him.players().stream().filter(player -> Math.abs(player.getY() - place.getY()) <= REACH_UP
                && circle.hits(player.getX() - place.getX(), player.getZ() - place.getZ())).toList();
    }

    private static Vector push(Player player, Location from) {
        Vector away = player.getLocation().toVector().subtract(from.toVector()).setY(0);
        return away.lengthSquared() < 0.01 ? new Vector(0, LIFT, 0) : away.normalize().multiply(PUSH).setY(LIFT);
    }

    private void blow(Player player, double damage, Vector push) {
        // Whoever rolled through it is not thrown away either.
        if (!him.nip(player, damage)) return;
        player.setVelocity(push);
        Key hit = him.form().hit();
        if (hit != null) play(player.getLocation(), hit, 1.2f, 1);
    }

    private static double away(Player player, Location place) {
        return Math.hypot(player.getX() - place.getX(), player.getZ() - place.getZ());
    }

    private static void play(Location place, Key sound, float volume, float pitch) {
        place.getWorld().playSound(Sound.sound(sound, Sound.Source.HOSTILE, volume, pitch), place.getX(), place.getY() + 1, place.getZ());
    }

    // -- Their threads

    /** @param damage after what its armor has taken off */
    void onHurt(@NotNull GildedHand hand, @NotNull DamageSource source, double damage) {
        boolean holds = hand.isDoing(GRIP);
        him.feel(source, damage);
        if (him.isDeadOrDying() || hands.get(hand.side()) != hand) return;
        double share = him.shareOf(damage);
        boolean snaps = hand.wear(share / THREAD_SHARE);
        if (holds) him.loosen(share, snaps);
        if (snaps) cut(hand);
    }

    /** For testing. @return whether there was one to cut */
    boolean cutNext() {
        GildedHand hand = isUp(Side.RIGHT) ? hands.get(Side.RIGHT) : isUp(Side.LEFT) ? hands.get(Side.LEFT) : null;
        if (hand == null) return false;
        if (hand.isDoing(GRIP)) him.loosen(0, true);
        cut(hand);
        return true;
    }

    private void cut(GildedHand hand) {
        // A blow of both hands does not come with only one of them. Whatever has landed stays where it is.
        boolean spoils = hand.threatens();
        hand.cut();
        play(hand.place(), SNAP, 2.5f, 0.5f);
        play(hand.place(), SHATTER, 2.5f, 0.6f);
        plan = null;
        tense.clear();
        if (spoils) {
            marks.forEach(Telegraph::close);
            marks.clear();
        }
        Side other = hand.side().other();
        if (!isUp(other)) {
            him.collapse();
            return;
        }
        hands.get(other).hurry();
        if (spoils && hands.get(other).threatens()) hands.get(other).rest();
    }

    // -- For testing

    /**
     * Both hands stop, and those that lie there get up again if the attack needs them.
     *
     * @return what he does himself, or null if he has no hands
     */
    @Nullable String rehearse(@NotNull Attack attack) {
        calm();
        if (hands.size() < Side.values().length) return null;
        for (GildedHand hand : hands.values()) {
            if (hand.isCut() && (attack.needsBoth() || !isUp(hand.side().other()))) hand.mend(newThread());
            if (attack.needsBoth()) hand.renew();
            if (!hand.isCut()) hand.rest();
        }
        plan(new Plan(attack, sideFor(attack)));
        return plan.attack.body(plan.side);
    }
}
