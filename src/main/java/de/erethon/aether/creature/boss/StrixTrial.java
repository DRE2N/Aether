package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.StrixSettings;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.spells.vfx.BlockBurst;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;

/**
 * A riddle that Strix sets from her perch. It has rounds with a time each, shown at the top of the screen. A solved round
 * hurts her, a lost one hurts everybody, and enough solved rounds pass the trial.
 *
 * <p>A trial says what a round is: it builds it up in {@link #start}, watches the players in {@link #during} and calls
 * {@link #solve} or {@link #fail} once. Everything it shows, places or plans has to come from the methods of
 * {@link StrixSection}. Marks, blasts and plans are then gone as soon as the round is decided, and props, creatures and
 * blocks when the trial is over. What has to go between two rounds, or has been made in another way, goes in
 * {@link #clear}.
 *
 * <p>It must not hurt her by itself, move her or anybody to another hall, remember anything in static fields, or wait with
 * tasks of the server. It never knows whether its ticks go on: the group can be wiped or start again at any time.
 */
abstract class StrixTrial extends StrixSection {

    private enum Stage { INTRO, PRELUDE, ROUND, AFTER }

    private static final Key LOST = Key.key("item.mace.smash_ground_heavy");
    private static final Key SOLVED = Key.key("block.beacon.power_select");
    private static final Key CHAPTER = Key.key("block.bell.resonate");
    private static final int INTRO = 80;
    private static final int PAUSE = 60;
    private static final Title.Times TITLE = Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(3000), Duration.ofMillis(600));

    private Stage stage = Stage.INTRO;
    private int round = -1;
    private int left = INTRO;
    private int total = INTRO;
    private int solved;
    private boolean lastSolved;
    private boolean passed;
    private boolean over;

    StrixTrial(@NotNull StrixBoss her) {
        super(her);
    }

    // -- What a trial is

    /** Its name in the language of the player, shown large before it begins. */
    protected abstract @NotNull Component name();

    /** One short sentence below the name that says what to do. */
    protected abstract @NotNull Component rule();

    /** What stands above the time in this round. */
    protected abstract @NotNull Component task(int round);

    /** How many rounds it has. The first one is 0. */
    protected int rounds() {
        return 3;
    }

    /** Ticks for this round. */
    protected abstract int time(int round);

    /** Ticks between {@link #begin} and {@link #start} in which the players only watch, for example while she reads. */
    protected int prelude(int round) {
        return 0;
    }

    /** The round is about to begin. Only needed together with {@link #prelude}. */
    protected void begin(int round) {
    }

    /** The time runs. */
    protected abstract void start(int round);

    /** Every tick while the time runs, with the ticks that are left. Call {@link #solve} or {@link #fail} from here. */
    protected void during(int round, int left) {
    }

    /** The time is over and nobody has decided the round yet. */
    protected void onTimeUp(int round) {
        fail();
    }

    /** The round is decided, or the trial ends in the middle of it. Marks, blasts and plans are already gone. */
    protected void clear(int round) {
    }

    /**
     * What a lost round costs right away. Usually a wave that everybody has to roll through.
     *
     * @return ticks until that is over
     */
    protected int punish(int round) {
        players().forEach(player -> cue(player, DodgeCue.TICKS));
        later(DodgeCue.TICKS, () -> {
            play(LOST, 1.4f, 0.7f);
            for (Player player : players()) {
                ink(player.getLocation().add(0, 0.6, 0), 30, 0.6, 0.4, 0.05);
                her.hurt(player, "lostRound", settings().trials().failDamage(), 0.4);
            }
        });
        return DodgeCue.TICKS + 10;
    }

    /** Asked after the last round, unless {@link #finish} has already said so. */
    protected boolean isPassed(int solved) {
        return solved >= settings().trials().toPass();
    }

    // -- What it can use besides the methods of a section

    protected final void ink(@NotNull Location place, int count, double wide, double high, double speed) {
        PlainParticles.show(her.getBukkitLivingEntity(), place, viewer -> viewer.spawnParticle(Particle.SQUID_INK, place, count, wide, high, wide, speed));
        BlockBurst.pieces(her.getBukkitLivingEntity(), place, Material.BLACK_CONCRETE, count, wide, high);
    }

    protected final @NotNull StrixSettings settings() {
        return her.settings();
    }

    /** How many players it is for: everybody who can fight right now, at least 1. */
    protected final int size() {
        return Math.max(1, players().size());
    }

    protected final int round() {
        return round;
    }

    /** Whether the time of a round runs and nobody has decided it yet. */
    protected final boolean isRunning() {
        return stage == Stage.ROUND;
    }

    /**
     * The round is solved. Does nothing if it is already decided.
     *
     * @param from where the bolt comes from that hits her
     */
    protected final void solve(@NotNull Location from) {
        if (!isRunning()) return;
        solved++;
        wound(from, settings().trials().roundDamage());
        decide(true, PAUSE);
    }

    /** The round is lost. Does nothing if it is already decided. */
    protected final void fail() {
        if (!isRunning()) return;
        decide(false, 0);
        left = total = Math.max(PAUSE, punish(round));
    }

    private void decide(boolean solved, int pause) {
        stage = Stage.AFTER;
        lastSolved = solved;
        left = total = pause;
        quiet();
        clear(round);
        if (solved) play(SOLVED, 1.2f, 1.4f);
    }

    /** Gives them at least that much time, for example because there are fewer of them now. */
    protected final void atLeast(int ticks) {
        if (!isRunning() || left >= ticks) return;
        left = ticks;
        total = Math.max(total, ticks);
    }

    /** Hurts her with a bolt, without deciding anything. For trials in which a round is won bit by bit. */
    protected final void wound(@NotNull Location from, double share) {
        her.wound(from, share);
    }

    /** Ends the whole trial with this result, and without a punishment. */
    protected final void finish(boolean passed) {
        if (over) return;
        over = true;
        this.passed = passed;
        quiet();
        if (stage == Stage.PRELUDE || stage == Stage.ROUND) clear(round);
        stage = Stage.AFTER;
    }

    /** Whether she reads from her book until she is told to stop. */
    protected final void read(boolean reads) {
        her.rest(reads ? "perch_read" : "perch");
    }

    /** She lifts her hammer. It comes down {@link StrixMoves#GAVEL_AT} ticks later. */
    protected final void gavel() {
        her.gavel();
    }

    /** Her gaze from the perch, see {@link StrixGaze#TICKS}. Whoever looks at her then turns to porcelain. */
    protected final void gaze() {
        her.gazeFromPerch();
    }

    /** One player reads this above the time instead of the task. Has to be called every tick. */
    protected final void tell(@NotNull Player player, @NotNull Component text, @NotNull OmenBar.Mood mood) {
        her.omen.tell(player, text, mood, share());
    }

    /**
     * A gladiator that nobody has defeated. It waits where it stands until she comes down, and then fights on her side with
     * the health it has left. The trial must not touch it any more.
     */
    protected final void handOver(@NotNull AetherBaseMob gladiator) {
        release(gladiator);
        her.takeOver(gladiator);
    }

    // -- The course of it

    final boolean passed() {
        return passed;
    }

    /** For testing: decides the running round. */
    final void settle(boolean solves) {
        if (stage == Stage.INTRO || stage == Stage.PRELUDE) begin();
        if (solves) solve(middle());
        else fail();
    }

    private double share() {
        return total == 0 ? 1 : Math.clamp((double) left / total, 0, 1);
    }

    @Override
    protected final boolean tick() {
        if (over) return true;
        if (age() == 1) announce();
        show();
        left--;
        if (stage == Stage.ROUND) during(round, left);
        // It has been decided just now.
        if (over) return true;
        if (left > 0) return false;
        switch (stage) {
            case INTRO -> next();
            case PRELUDE -> begin();
            case ROUND -> onTimeUp(round);
            case AFTER -> next();
        }
        return over;
    }

    private void announce() {
        play(CHAPTER, 1.5f, 0.6f);
        players().forEach(player -> player.showTitle(Title.title(name(), her.omen.hasHints() ? rule() : Component.empty(), TITLE)));
    }

    private void next() {
        if (++round >= rounds()) {
            finish(isPassed(solved));
            return;
        }
        begin(round);
        int prelude = prelude(round);
        if (prelude <= 0) begin();
        else {
            stage = Stage.PRELUDE;
            left = total = prelude;
        }
    }

    private void begin() {
        if (round < 0) begin(round = 0);
        stage = Stage.ROUND;
        left = total = Math.max(1, time(round));
        start(round);
    }

    private void show() {
        if (!her.omen.hasHints()) {
            boolean after = stage == Stage.AFTER;
            her.omen.state(name(), !after ? OmenBar.Mood.CHANCE : lastSolved ? OmenBar.Mood.DONE : OmenBar.Mood.DANGER, stage == Stage.ROUND ? share() : 1);
            return;
        }
        switch (stage) {
            case INTRO -> her.omen.show(name(), OmenBar.Mood.CHANCE, 1);
            case PRELUDE -> her.omen.show(task(round), OmenBar.Mood.CHANCE, 1);
            case ROUND -> her.omen.show(task(round), OmenBar.Mood.CHANCE, share());
            case AFTER -> her.omen.show(Component.translatable(lastSolved ? "aether.strix.solved" : "aether.strix.failed"), lastSolved ? OmenBar.Mood.DONE : OmenBar.Mood.DANGER, share());
        }
    }

    @Override
    protected void onClose() {
        if (!over && round >= 0 && stage != Stage.AFTER) clear(round);
        her.rest("perch");
    }
}
