package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.StrixSettings;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static de.erethon.aether.creature.boss.StrixMoves.*;

/**
 * She comes down and fights herself. Everything that she still wears gives her one more attack: her book makes it dark,
 * her hammer speaks the verdict, and her laurel calls gladiators.
 */
final class StrixFinale extends StrixSection {

    private static final Key IMPACT = Key.key("item.mace.smash_ground_heavy");
    private static final Key WINGS = Key.key("entity.ender_dragon.flap");
    private static final Key FEATHERS = Key.key("entity.breeze.shoot");
    private static final Key NIGHT_FALLS = Key.key("ambient.cave");
    private static final Key NIGHT = Key.key("aether", "strix_night");

    private static final int LANDING_WARNING = 16;
    private static final double LANDING_RADIUS = 8;
    private static final double LANDING_DAMAGE = 0.2;
    private static final double CRASH_RADIUS = 4;
    private static final double FEATHER_DAMAGE = 0.3;
    private static final int FEATHER_FLIGHT = 6;
    private static final double RING_DAMAGE = 0.35;
    private static final int RING_AHEAD = 14;
    /** She has lifted her hammer again after the last blow. */
    private static final int SENTENCE_AT = 78;
    private static final double JUMP_ARCH = 2.5;
    /** In the dark marks appear that late. */
    static final int DARK_AHEAD = 12;
    /** What needs all attention must not come at the same time as something else that does. */
    private static final int APART = 140;
    /** She does not land in the wall. */
    private static final double INSIDE = 19;

    private final StrixSettings.Finale settings;
    private final StrixSettings.Gaze gazes;
    private final StrixProgress progress;
    /** Blows that end if she is broken. */
    private final Blasts blows = new Blasts();
    private final Shots shots = new Shots();
    /** What has to come now, no matter who stands where. */
    private final Deque<String> due = new ArrayDeque<>();
    /** Whom the rings of each blow of her hammer have already caught. */
    private final List<Set<Player>> struck = List.of(new HashSet<>(), new HashSet<>(), new HashSet<>());
    private boolean landed;
    private int gazeIn;
    private int nightIn;
    private int verdictIn;
    /** Ticks for which it is still dark. */
    private int dark;
    private int summoned;
    private @Nullable StrixDive dive;
    private @Nullable StrixSentence sentence;
    private Location from;
    private Location goal;
    private @Nullable Telegraph landing;

    StrixFinale(@NotNull StrixBoss her, @NotNull StrixProgress progress) {
        super(her);
        this.progress = progress;
        settings = her.settings().finale();
        gazes = her.settings().gaze();
        gazeIn = gazes.everyTicks() / 2;
        nightIn = settings.nightEveryTicks() / 3;
        verdictIn = settings.verdictEveryTicks() / 2;
    }

    private boolean has(int hall) {
        return progress.isLost(hall);
    }

    @Override
    protected boolean tick() {
        blows.tick(players());
        shots.tick();
        if (!landed) {
            descend();
            return false;
        }
        if (dark > 0) {
            dark--;
            her.omen.show(Component.translatable("aether.strix.night"), OmenBar.Mood.DANGER, (double) dark / settings.nightTicks());
        }
        if (sentence != null && sentence.tick(players())) sentence = null;
        if (dive != null) {
            if (dive.tick(players())) dive = null;
            return false;
        }
        if (!her.isInScene() && !her.isBreakbarBroken()) {
            gazeIn--;
            nightIn--;
            verdictIn--;
        }
        if ("dive".equals(due.peek()) && her.isFree()) {
            due.poll();
            dive = new StrixDive(her, her.marksAhead());
        }
        return false;
    }

    // -- From the perch to the ground

    private void descend() {
        int age = age();
        Location middle = middle();
        her.omen.show(Component.translatable("aether.strix.descends"), OmenBar.Mood.DANGER, Math.clamp(1 - (double) age / TOUCHES, 0, 1));
        if (age == 1) {
            her.face(0);
            her.gesture("leave", 4);
            from = her.getBukkitEntity().getLocation();
        }
        if (age == LEAVE_OFF) play(WINGS, 1.6f, 0.6f);
        if (age == LEAVE + 1) her.pose("glide", 4);
        if (age == TOUCHES - LAND_AT - 1) her.gesture("land", 4);
        if (age == TOUCHES - LANDING_WARNING) {
            blows.strike(her.getBukkitLivingEntity(), Blasts.Area.circle(middle, LANDING_RADIUS), TelegraphStyle.STEEL, LANDING_WARNING, TelegraphVolume.NONE, hit -> hit.forEach(player -> her.hurt(player, LANDING_DAMAGE, 1)));
        }
        if (age > LEAVE_OFF && age <= TOUCHES) her.fly(between(from, middle, (double) (age - LEAVE_OFF) / (TOUCHES - LEAVE_OFF), JUMP_ARCH));
        if (age == TOUCHES) {
            her.touchDown();
            slam(middle, LANDING_RADIUS);
        }
        if (age < TOUCHES - LAND_AT + LAND) return;
        landed = true;
        her.fight();
    }

    private void slam(Location place, double radius) {
        play(place, IMPACT, 3, 0.6f);
        Telegraph.circle(place, radius).by(her.getBukkitLivingEntity()).aura().style(TelegraphStyle.QUAKE).volume(TelegraphVolume.WAVE).strike(12).show();
        place.getWorld().spawnParticle(Particle.BLOCK, place.clone().add(0, 0.3, 0), 160, radius / 2, 0.2, radius / 2, place.clone().subtract(0, 0.5, 0).getBlock().getBlockData());
    }

    // -- What comes when

    /** She has lost another third. */
    void onPhase() {
        if (has(StrixHalls.ARENA)) due.add("summon");
        if (has(StrixHalls.LIBRARY)) due.add("night");
        due.add("dive");
    }

    @Nullable String nextMove() {
        String next = due.peek();
        if (next != null) return next.equals("dive") ? null : due.poll();
        // One thing at a time: nobody can look away and carry the circle to somebody else.
        if (sentence != null || her.gaze().isComing()) return null;
        if (has(StrixHalls.LIBRARY) && nightIn <= 0) return "night";
        if (gazeIn <= 0) return "gaze";
        return has(StrixHalls.COURT) && verdictIn <= 0 ? "verdict" : null;
    }

    boolean isDark() {
        return dark > 0;
    }

    /** For testing. */
    void dive() {
        due.addFirst("dive");
    }

    // -- Her attacks

    void onMove(@NotNull String move, int frame) {
        switch (move) {
            case "gaze" -> {
                if (frame != 0) return;
                gazeIn = gazes.everyTicks();
                verdictIn = Math.max(verdictIn, APART);
                her.gaze().begin(StrixGaze.TICKS, gazes.damage());
            }
            case "night" -> {
                if (frame == NIGHT_AT) fallNight();
            }
            case "verdict" -> speak(frame);
            case "summon" -> {
                if (frame == SUMMON_AT) summon();
            }
            case "pounce" -> pounce(frame);
            case "fan" -> fan(frame);
            case "crash" -> {
                if (frame == CRASH_AT) slam(her.getBukkitEntity().getLocation(), CRASH_RADIUS);
                if (frame >= CRASH_AT && frame < CRASH_LIES) her.omen.show(Component.translatable("aether.strix.open"), OmenBar.Mood.CHANCE, 1 - (double) (frame - CRASH_AT) / (CRASH_LIES - CRASH_AT));
            }
            default -> { }
        }
    }

    private void fallNight() {
        nightIn = settings.nightEveryTicks();
        dark = settings.nightTicks();
        her.effects.show(NIGHT, dark);
        play(NIGHT_FALLS, 2, 0.6f);
    }

    private void speak(int frame) {
        if (frame == 0) {
            verdictIn = settings.verdictEveryTicks();
            gazeIn = Math.max(gazeIn, APART);
            goal = her.getBukkitEntity().getLocation();
        }
        if (frame < SENTENCE_AT) her.omen.show(Component.translatable("aether.strix.verdict"), OmenBar.Mood.DANGER, 1 - (double) frame / SENTENCE_AT);
        int ahead = Math.min(RING_AHEAD, her.marksAhead());
        for (int blow = 0; blow < HAMMER.size(); blow++) {
            if (frame == HAMMER.get(blow)) {
                play(goal, IMPACT, 3, 0.9f);
                struck.get(blow).clear();
            }
            for (int ring = 0; ring < RINGS; ring++) if (frame == ringAt(blow, ring) - ahead) ring(struck.get(blow), ring, ahead);
        }
        if (frame == SENTENCE_AT && sentence == null) sentence = new StrixSentence(her, players().get(random().nextInt(players().size())));
    }

    private void ring(Set<Player> caught, int ring, int ticks) {
        Blasts.Area area = ring == 0 ? Blasts.Area.circle(goal, RING) : Blasts.Area.ring(goal, ring * RING, (ring + 1) * RING);
        blows.strike(her.getBukkitLivingEntity(), area, TelegraphStyle.STEEL, ticks, TelegraphVolume.NONE, hit -> {
            for (Player player : hit) if (caught.add(player)) her.hurt(player, RING_DAMAGE, 0.3);
        });
    }

    private void summon() {
        her.screech();
        String kind = summoned++ % 2 == 0 ? "Strix_Murmillo" : "Strix_Retiarius";
        mob(kind, AetherBaseMob.class, StrixHalls.at(middle(), 180, StrixHalls.PLACE_RADIUS), her.settings().guardians().gladiatorHealth());
    }

    /** The circle follows somebody until she jumps, and then she goes exactly there. */
    private void pounce(int frame) {
        if (frame == 0) from = goal = null;
        if (frame <= POUNCE_FOLLOWS) {
            Player prey = her.prey();
            if (prey != null && players().contains(prey)) goal = reachable(prey.getLocation());
            if (goal == null) goal = her.getBukkitEntity().getLocation();
            if (landing != null) landing.move(goal);
            else if (frame >= POUNCE_AT - her.marksAhead()) landing = Telegraph.circle(goal, POUNCE_RADIUS * her.size()).by(her.getBukkitLivingEntity()).style(TelegraphStyle.STEEL).charge(POUNCE_AT - frame).show();
        }
        if (frame == POUNCE_FOLLOWS) {
            from = her.getBukkitEntity().getLocation();
            her.hover(true);
            play(from, WINGS, 2, 0.8f);
        }
        if (frame > POUNCE_FOLLOWS && frame <= POUNCE_AT) her.fly(between(from, goal, (double) (frame - POUNCE_FOLLOWS) / (POUNCE_AT - POUNCE_FOLLOWS), JUMP_ARCH));
        if (frame == POUNCE_AT) {
            landing = null;
            her.touchDown();
            slam(goal, POUNCE_RADIUS * her.size());
        }
    }

    private Location reachable(Location place) {
        Location here = her.getBukkitEntity().getLocation(), middle = middle();
        Vector way = place.toVector().subtract(here.toVector()).setY(0);
        if (way.length() > POUNCE_FAR) way.normalize().multiply(POUNCE_FAR);
        Vector away = here.toVector().add(way).subtract(middle.toVector()).setY(0);
        if (away.length() > INSIDE) away.normalize().multiply(INSIDE);
        return middle.add(away);
    }

    private void fan(int frame) {
        int marked = Math.max(FAN_AIMS, FAN_AT - her.marksAhead());
        if (frame == marked) {
            goal = her.getBukkitEntity().getLocation();
            Set<Player> caught = new HashSet<>();
            for (Vector way : StrixMoves.fan(her.facing())) {
                blows.strike(her.getBukkitLivingEntity(), Blasts.Area.lane(goal, way, FAN_LENGTH, FAN_WIDTH), TelegraphStyle.STEEL, FAN_AT - marked, TelegraphVolume.NONE, hit -> {
                    for (Player player : hit) if (caught.add(player)) her.hurt(player, FEATHER_DAMAGE, 0.5);
                });
            }
        }
        if (frame != FAN_AT) return;
        play(goal, FEATHERS, 2.5f, 0.8f);
        Location breast = goal.clone().add(0, 1, 0);
        for (Vector way : StrixMoves.fan(her.facing())) shots.fly(Shots.Kind.FEATHER, breast.clone().add(way.clone().multiply(2)), breast.clone().add(way.clone().multiply(FAN_LENGTH)), FEATHER_FLIGHT, 0);
    }

    /** She kneels, and whatever she was about to do does not come any more. */
    void onBreak() {
        blows.clear();
        her.gaze().stop();
        if (landing != null) landing.close();
        landing = null;
        her.touchDown();
    }

    @Override
    protected void onClose() {
        if (dive != null) dive.close();
        if (sentence != null) sentence.close();
        if (landing != null) landing.close();
        // In the middle of a jump she would die in the air.
        if (landed && her.isNoGravity()) her.touchDown();
        blows.clear();
        shots.clear();
        her.effects.hide(NIGHT);
    }
}
