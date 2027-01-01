package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static de.erethon.aether.creature.boss.BossMove.Purpose.*;

/**
 * Iva and Oren, the Twice-Born. They share one thread of life, so only one of them is alive at a time, each in a world
 * of their own. First Oren fights alone and seems to die, then Iva climbs out of his reflection. After that the one
 * below the water swims under the players and prepares blows that everybody can see. Then the living twin pulls on the
 * thread between them. Whoever breaks it in time ends all that. Otherwise the worlds flip, and the blows strike one
 * after another, in the order in which they were made. Whoever is above when the thread runs out falls, and the other one comes for revenge.
 */
public class TwinsBoss extends ActionBoss {

    static final BossForm OREN = BossForm.of("twin_oren",
                    BossMove.of("slash", 52, 0, 6.5, 27, Strike.sweep(32, 5.6, 200, 0.42)).then(40, "backhand").often(3),
                    BossMove.of("backhand", 44, 0, 5, 9, Strike.sweep(13, 5.6, 210, 0.36)).then(26, "slam", "thrust").against(BEHIND),
                    BossMove.of("slam", 68, 0, 6.5, 33, Strike.line(37, 6.6, 2.4, 0.7), Strike.circle(38, 2.8, 5, 0.35)),
                    BossMove.of("thrust", 50, 4, 11, 23, Strike.line(25, 6.8, 1.8, 0.5)).dash(22, 27, 0.95).against(PUNISH).often(3),
                    BossMove.of("wheel", 66, 0, 5, 20, Strike.circle(27, 5.4, 0, 0.3), Strike.circle(36, 5.4, 0, 0.3), Strike.circle(44, 5.4, 0, 0.3)).dash(26, 44, 0.12).against(CROWD))
            .walks(0.9, 2.8, 7).pauses(34).staggers(90).sounds("aether:twins.oren.swing", "aether:twins.oren.hit").sight(Key.key("aether", "twins_waking"))
            // The water always shows the world of the other one.
            .reflects(0xBFD2E6);

    static final BossForm IVA = BossForm.of("twin_iva",
                    BossMove.of("flurry", 66, 0, 5.5, 38, Strike.sweep(12, 4.6, 170, 0.16), Strike.sweep(20, 4.8, 170, 0.16), Strike.line(42, 5.2, 2.6, 0.42)).dash(10, 21, 0.14).then(52, "dash").often(3),
                    BossMove.of("snip", 58, 2, 7.5, 27, Strike.line(30, 5.8, 3, 0.62)).dash(27, 31, 0.5),
                    BossMove.of("dash", 44, 4, 15, 17, Strike.line(21, 3.4, 3, 0.28), Strike.line(23, 3.4, 3, 0.28)).dash(18, 25, 1.35).then(30, "flurry", "whirl").against(PUNISH).often(3),
                    BossMove.of("whirl", 64, 0, 4.5, 16, Strike.circle(20, 4.7, 0, 0.16), Strike.circle(30, 4.7, 0, 0.16), Strike.circle(42, 4.7, 0, 0.16)).dash(20, 44, 0.2).against(CROWD),
                    BossMove.of("needles", 50, 6, 18, 21, Strike.sweep(22, 15, 38, 0.3)))
            .walks(1.3, 2.5, 11).pauses(16).staggers(80).sounds("aether:twins.iva.swing", "aether:twins.iva.hit").sight(Key.key("aether", "twins_hollow")).reflects(0xE0301F);

    private static final Key TO_WAKING = Key.key("aether", "twins_to_waking");
    private static final Key TO_HOLLOW = Key.key("aether", "twins_to_hollow");
    private static final Key DREAD = Key.key("aether", "twins_dread");
    private static final Key CRACK = Key.key("aether", "twins_crack");
    private static final Key DREAD_SOUND = Key.key("aether", "twins.dread");
    private static final Key TEAR_SOUND = Key.key("aether", "twins.tear");
    private static final Key THREAD_SOUND = Key.key("aether", "twins.thread");
    private static final Key STAGGER_SOUND = Key.key("aether", "twins.stagger");
    private static final Key SLAM_SOUND = Key.key("aether", "twins.oren.slam");
    private static final Key IVA_SWING = Key.key("aether", "twins.iva.swing");

    /** The shaders read the time of the world, and one tear of theirs lasts this long. A flip has to begin on such a tick. */
    private static final int TEAR_PERIOD = 40;
    private static final int TEAR_TICKS = 26;
    /** The other twin appears while the tear covers the middle of the picture. */
    private static final int SWAP_TICKS = 6;
    /** Until the thread tears in the animation. So long others can stop it. */
    private static final int PULL_TICKS = 65;
    /** Share of the health that cuts the thread while one of them pulls on it. */
    private static final double THREAD_SHARE = 0.03;
    /** Less than the animation, even with the wait for the next tear, or he would stand up again. */
    private static final int FALSE_DEATH_TICKS = 50;
    private static final int RISE_TICKS = 84;
    /** So much of a death is over when the worlds flip, at most. */
    private static final int DEATH_SEEN = 45;
    private static final int CRACK_TICKS = 10;
    /** From one flip to the next pull on the thread. */
    private static final int CALM_TICKS = 360;
    /** The first time there is only one blow, so that everybody sees how it works. */
    private static final int FIRST_CALM_TICKS = 150;
    /** Ticks before the pull at which the one below sets out for a blow. Each has to be done before the next. */
    private static final int[] BLOWS_BEFORE_PULL = {255, 170, 85};
    /** Ticks after the flip, when everybody can see again. */
    private static final int FIRST_BLOW = 34;
    private static final int BLOW_GAP = 14;
    private static final double BLOW_DAMAGE = 0.22;
    private static final int BREATHER = 12;
    private static final int THREAD_CUT_TICKS = 50;
    private static final BossMove FROM_IVA = IVA.move("snip");
    private static final BossMove FROM_OREN = OREN.move("slam");

    /** How far the water of their hall reaches from its middle. */
    private static final double WATER = 24;
    /** Until the one who is left does it for the first time, and then from one time to the next. */
    private static final int FIRST_RAGE_TICKS = 60;
    private static final int RAGE_TICKS = 260;
    private static final int RAGE_CHAIN = 6;
    /** Ticks between two threads that she lays, and between two that strike. */
    private static final int WEAVE_GAP = 9;
    private static final int WEB_GAP = 7;
    private static final int WEB_FIRST = 64;
    private static final double WEB_DAMAGE = 0.18;
    /** Waves as wide as the gaps between them. The next ones come where the gaps were. */
    private static final double WAVE_WIDTH = 5;
    private static final int WAVES = 4;
    private static final int WAVE_GAP = 26;
    private static final double WAVE_DAMAGE = 0.3;
    private static final int FRAYED = 4;

    private static final int FALSE_VICTORY = 1;
    private static final int ONE_THREAD = 2;
    private static final int LAST_ONE = 3;
    private static final double OREN_ENDS = 0.634;
    private static final double IVA_ENDS = 0.407;
    private static final double THREAD_ENDS = 0.181;
    private static final Component OREN_NAME = Component.text("Oren");
    private static final Component IVA_NAME = Component.text("Iva");

    /** Time of the world at which the worlds flip, 0 while none is planned. */
    private long flipAt;
    /** Ticks until the next pull on the thread, while both of them are bound to it. */
    private int calm;
    private int calmAtFirst;
    /** Ticks in which it is still said that the thread is cut. */
    private int cut;
    /** Ticks after the flip until the last blow has landed. */
    private int blows;
    /** The first of them has fallen, and the other one is not there yet. */
    private boolean falling;
    /** Ticks in which the one who is left rises. */
    private int grief;
    /** Ticks until the ability that they only have alone. */
    private int rage;
    /** Ticks since she has begun to weave, or -1. */
    private int weaving = -1;
    /** Waves that still come, the next one as soon as the last one has passed. */
    private int waves;
    private boolean nextWave;
    private Vector tide = new Vector(1, 0, 0);
    /** Until the first blow of that ability, as long as breaking them prevents it. */
    private int warning;
    private int warningAtFirst = 1;
    private final Deque<Tether> web = new ArrayDeque<>();
    private final List<Tether> frayed = new ArrayList<>();
    /** Ticks since the last flip has begun, or -1. */
    private int tearing = -1;

    protected TwinsBoss(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public TwinsBoss(NPCData data, World world) {
        this(data, world, null);
    }

    public TwinsBoss(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, OREN);
        phaseThresholds = new double[]{OREN_ENDS, IVA_ENDS, THREAD_ENDS};
        postureShare = 0.12;
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        // The other one waits below the water, whoever is alive.
        reflect(IVA.model());
    }

    /** At first each of them has a life of their own. Nothing says that there is more to come. */
    @Override
    public Component barName() {
        return switch (getCurrentPhase()) {
            case 0 -> OREN_NAME;
            case FALSE_VICTORY, LAST_ONE -> form() == OREN ? OREN_NAME : IVA_NAME;
            default -> super.barName();
        };
    }

    @Override
    public double barShare() {
        double health = getHealth() / getMaxHealth();
        return Math.clamp(switch (getCurrentPhase()) {
            case 0 -> (health - OREN_ENDS) / (1 - OREN_ENDS);
            case FALSE_VICTORY -> form() == OREN ? 0 : (health - IVA_ENDS) / (OREN_ENDS - IVA_ENDS);
            default -> health / IVA_ENDS;
        }, 0, 1);
    }

    /** While he lies there as if it were over, there is nothing left to show. */
    @Override
    public boolean isBarShown() {
        return !falling && (getCurrentPhase() != FALSE_VICTORY || form() == IVA);
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        if (tearing >= 0 && ++tearing == SWAP_TICKS) swapTwins();
        if (tearing >= TEAR_TICKS) tearing = -1;
        echoes.tick(fighters, player -> hurt(player, getCurrentPhase() != LAST_ONE ? BLOW_DAMAGE : form() == IVA ? WEB_DAMAGE : WAVE_DAMAGE, 0.4), this::landed);
        if (getCurrentPhase() == ONE_THREAD) tickThread(fighters);
        if (getCurrentPhase() == LAST_ONE) tickAlone(fighters);
        if (flipAt != 0 && level().getGameTime() >= flipAt) flip();
    }

    private void tickThread(List<Player> fighters) {
        drawThread();
        if (cut > 0) cut--;
        if (flipAt != 0) {
            omen.show(Component.translatable("aether.twins.cut", form() == OREN ? OREN_NAME : IVA_NAME), OmenBar.Mood.CHANCE, (double) (flipAt - level().getGameTime()) / PULL_TICKS);
            return;
        }
        if (blows > 0) {
            blows--;
            omen.show(Component.translatable("aether.twins.order"), OmenBar.Mood.DANGER, (double) blows / (FIRST_BLOW + 2 * BLOW_GAP));
            return;
        }
        if (cut > 0) omen.show(Component.translatable("aether.twins.torn"), OmenBar.Mood.DONE, 1);
        else omen.show(Component.translatable("aether.twins.coming", form() == OREN ? IVA_NAME : OREN_NAME), OmenBar.Mood.DANGER, (double) Math.max(0, calm) / calmAtFirst);
        if (tearing >= 0) return;
        // While one of them kneels, the other one goes on.
        calm--;
        for (int before : BLOWS_BEFORE_PULL) if (calm == before) sendBelow(fighters.get(ThreadLocalRandom.current().nextInt(fighters.size())));
        // The flip has to begin on such a tick at which a tear can begin.
        if (calm <= 0 && !isBreakbarBroken() && Math.floorMod(level().getGameTime() + PULL_TICKS, TEAR_PERIOD) == 0) pull();
    }

    // -- The one who is left

    private void tickAlone(List<Player> fighters) {
        boolean oren = form() == OREN;
        if (falling) {
            omen.show(Component.translatable("aether.twins.gone", oren ? OREN_NAME : IVA_NAME), OmenBar.Mood.DONE, 1);
            return;
        }
        if (grief > 0) {
            int half = RISE_TICKS / 2;
            if (--grief >= half) omen.show(Component.translatable("aether.twins.gone", oren ? IVA_NAME : OREN_NAME), OmenBar.Mood.DONE, 1);
            else omen.show(Component.translatable("aether.twins.alone", oren ? OREN_NAME : IVA_NAME), OmenBar.Mood.DANGER, (double) grief / half);
            if (grief > 0) return;
            omen.hide();
            effects.show(CRACK, CRACK_TICKS);
            sound(DREAD_SOUND, 3, 1.3f);
            rage = FIRST_RAGE_TICKS;
        }
        drawFrayed();
        if (weaving >= 0) weave(fighters);
        if (nextWave) wave(WAVE_GAP);
        if (warning > 0 && --warning > 0) {
            omen.show(Component.translatable(oren ? "aether.twins.flood" : "aether.twins.web", oren ? OREN_NAME : IVA_NAME), OmenBar.Mood.CHANCE, (double) warning / warningAtFirst);
        } else omen.hide();
        if (rage > 0) rage--;
        if (rage > 0 || isAttacking() || isInScene() || isBreakbarBroken() || !echoes.isEmpty()) return;
        rage = RAGE_TICKS;
        sound(DREAD_SOUND, 3, 1);
        if (oren) {
            // The first waves come from his blade.
            int blow = FROM_OREN.strikes().getFirst().tick() + 1;
            playStoppableScene("slam", FROM_OREN.ticks(), 4, THREAD_SHARE);
            warn(blow);
            tide = facing();
            waves = WAVES;
            wave(blow);
        } else {
            playStoppableScene("pull", WEB_FIRST + WEB_GAP * (RAGE_CHAIN - 1), 4, THREAD_SHARE);
            warn(WEB_FIRST);
            weaving = 0;
        }
    }

    private void warn(int ticks) {
        warning = ticks;
        warningAtFirst = ticks;
    }

    /** She lays loose threads where players stand, and then pulls them tight in the same order. */
    private void weave(List<Player> fighters) {
        int laid = weaving / WEAVE_GAP;
        if (weaving++ % WEAVE_GAP != 0) return;
        if (laid >= RAGE_CHAIN) {
            weaving = -1;
            return;
        }
        Location place = fighters.get(ThreadLocalRandom.current().nextInt(fighters.size())).getLocation();
        Echoes.Lane lane = across(place.toVector(), new Vector(1, 0, 0).rotateAroundY(ThreadLocalRandom.current().nextDouble(Math.PI)), 2.4);
        echoes.strikeIn(getBukkitLivingEntity(), TelegraphStyle.BLOOD, List.of(lane), WEB_FIRST + laid * WEB_GAP - laid * WEAVE_GAP);
        Tether thread = thread();
        thread.hold(lane.from().clone().add(0, 1, 0), lane.end().add(0, 1, 0), 0.5, false);
        web.add(thread);
        sound(IVA_SWING, 1.2f, 1.4f);
    }

    /** Every second time they come where the gaps were, and after both from another side. */
    private void wave(int ticks) {
        nextWave = false;
        int number = WAVES - waves--;
        if (number > 0 && number % 2 == 0) tide = tide.clone().rotateAroundY(Math.PI / 2);
        Vector aside = tide.clone().rotateAroundY(Math.PI / 2);
        List<Echoes.Lane> lanes = new ArrayList<>();
        for (double way = number % 2 == 0 ? 0 : WAVE_WIDTH; way < WATER; way += 2 * WAVE_WIDTH) {
            lanes.add(across(home().toVector().add(aside.clone().multiply(way)), tide, WAVE_WIDTH));
            if (way > 0) lanes.add(across(home().toVector().subtract(aside.clone().multiply(way)), tide, WAVE_WIDTH));
        }
        echoes.strikeIn(getBukkitLivingEntity(), TelegraphStyle.STEEL, lanes, ticks);
    }

    /** A lane through this place from one end of the water to the other. */
    private Echoes.Lane across(Vector place, Vector way, double width) {
        Location middle = home();
        Vector from = place.clone().subtract(middle.toVector()).setY(0);
        double along = from.dot(way);
        double half = Math.sqrt(Math.max(4, WATER * WATER - from.lengthSquared() + along * along));
        return Echoes.Lane.through(middle.add(from.subtract(way.clone().multiply(along))), way, 2 * half, width);
    }

    private void calmDown() {
        weaving = -1;
        waves = 0;
        nextWave = false;
        warning = 0;
        echoes.clear();
        web.forEach(Tether::snap);
        web.clear();
    }

    /** What is left of the thread flutters behind the one who is alone. */
    private void drawFrayed() {
        Vector back = facing().multiply(-1);
        Vector aside = back.clone().rotateAroundY(Math.PI / 2);
        Location from = getBukkitEntity().getLocation().add(back.clone().multiply(0.35 * size())).add(0, 1.5 * size(), 0);
        for (int i = 0; i < FRAYED; i++) {
            if (frayed.size() <= i) frayed.add(thread());
            double side = i - (FRAYED - 1) / 2.0;
            Vector way = back.clone().multiply(1.5 + 0.3 * Math.sin(tickCount * 0.11 + i))
                    .add(aside.clone().multiply(side * 0.5 + 0.35 * Math.sin(tickCount * 0.15 + i * 2)))
                    .setY(-0.3 - 0.2 * i % 0.5 + 0.35 * Math.sin(tickCount * 0.13 + i * 1.7));
            frayed.get(i).hold(from, from.clone().add(way.multiply(size())), 0.25, false);
        }
    }

    private void rest(int ticks) {
        calm = ticks;
        calmAtFirst = ticks;
    }

    /** The one below leaves its place, and where it attacks a blow stays behind. */
    private void sendBelow(Player prey) {
        boolean iva = form() == OREN;
        reflection().hunt(prey, iva ? FROM_IVA : FROM_OREN, place -> {
            if (getCurrentPhase() != ONE_THREAD) return;
            Vector way = place.getDirection();
            // Her threads cross each other, and his sword falls along one line.
            List<Echoes.Lane> lanes = iva
                    ? List.of(Echoes.Lane.through(place, way.clone().rotateAroundY(Math.PI / 4), 22, 2.4), Echoes.Lane.through(place, way.clone().rotateAroundY(-Math.PI / 4), 22, 2.4))
                    : List.of(Echoes.Lane.through(place, way, 20, 5));
            echoes.add(getBukkitLivingEntity(), iva ? TelegraphStyle.BLOOD : TelegraphStyle.STEEL, lanes);
            sound(iva ? IVA_SWING : SLAM_SOUND, 1.6f, 0.7f);
        });
    }

    private void pull() {
        flipAt = level().getGameTime() + PULL_TICKS;
        playStoppableScene("pull", PULL_TICKS + SWAP_TICKS + 1, 4, THREAD_SHARE);
        reflection().recall();
        reflection().play("pull");
        effects.show(DREAD);
        sound(DREAD_SOUND, 3, 1);
    }

    @Override
    protected void onStopped() {
        if (getCurrentPhase() == LAST_ONE) {
            calmDown();
            sound(THREAD_SOUND, 3, 1.2f);
            return;
        }
        flipAt = 0;
        cut = THREAD_CUT_TICKS;
        echoes.clear();
        effects.hide(DREAD);
        reflection().play("stagger");
        tether.snap();
        sound(THREAD_SOUND, 3, 1.2f);
        rest(CALM_TICKS);
    }

    /** It hangs loose at first, and is tight when one of them pulls on it. */
    private void drawThread() {
        Location below = reflection().place();
        // While the torn one is still shown, there is no new one yet.
        if (below == null || cut > 0) return;
        Location from = getBukkitEntity().getLocation().add(facing().multiply(0.7 * size())).add(0, 1.7 * size(), 0);
        boolean pulled = flipAt != 0;
        tether.hold(from, below.add(0, -1.7 * size(), 0), pulled ? 0 : 0.2 + 0.8 * Math.clamp((double) calm / calmAtFirst, 0, 1), pulled);
    }

    private void landed(List<Echoes.Lane> lanes) {
        // The one who made them is alive now.
        boolean iva = form() == IVA;
        if (getCurrentPhase() == LAST_ONE) {
            if (iva && !web.isEmpty()) web.poll().pluck(LASH_TICKS);
            if (!iva) lanes.forEach(lane -> lane.flash(getBukkitLivingEntity(), TelegraphStyle.STEEL));
            nextWave = waves > 0;
            sound(iva ? IVA_SWING : SLAM_SOUND, 2, 1);
            return;
        }
        for (Echoes.Lane lane : lanes) {
            Location start = lane.from().clone().add(0, 1, 0);
            if (iva) {
                lash(start, start.clone().add(lane.direction().clone().multiply(lane.length())));
                continue;
            }
            lane.flash(getBukkitLivingEntity(), TelegraphStyle.FROST);
            for (double way = 0.5; way < lane.length(); way += 1) {
                Location point = lane.from().clone().add(lane.direction().clone().multiply(way)).add(0, 0.2, 0);
                PlainParticles.show(getBukkitLivingEntity(), point, viewer -> viewer.spawnParticle(Particle.SPLASH, point, 10, lane.width() / 4, 0.3, lane.width() / 4, 0.2));
            }
        }
        sound(iva ? IVA_SWING : SLAM_SOUND, 2, 1);
    }

    private void flip() {
        flipAt = 0;
        tearing = 0;
        cannotBeStopped();
        effects.hide(DREAD);
        effects.hide(form().sight());
        effects.show(form() == OREN ? TO_HOLLOW : TO_WAKING, TEAR_TICKS);
        sound(TEAR_SOUND, 3, 1);
        if (getCurrentPhase() != ONE_THREAD) return;
        blows = echoes.release(FIRST_BLOW, BLOW_GAP);
        rest(CALM_TICKS);
    }

    private void swapTwins() {
        BossForm gone = form();
        changeForm(gone == OREN ? IVA : OREN);
        reflect(gone.model());
        if (getCurrentPhase() == LAST_ONE) {
            // The fallen one goes on dying below and sinks.
            falling = false;
            reflection().die(DEATH_SEEN);
            grief = RISE_TICKS;
            playScene("rise", RISE_TICKS, 0);
        } else if (getCurrentPhase() == FALSE_VICTORY) {
            playScene("rise", RISE_TICKS, 0);
        } else {
            // First the blows from below, then their maker.
            endScene();
            holdBack(blows + BREATHER);
        }
    }

    /** @param ticks at least this long, until the next moment at which a tear can begin */
    private void planFlip(int ticks) {
        long at = level().getGameTime() + ticks;
        flipAt = at + Math.floorMod(-at, TEAR_PERIOD);
    }

    @Override
    protected void onPhaseStart(int phase) {
        super.onPhaseStart(phase);
        if (phase == FALSE_VICTORY) {
            // He falls, and everybody believes it.
            planFlip(FALSE_DEATH_TICKS);
            playScene("death", (int) (flipAt - level().getGameTime()) + SWAP_TICKS + 1, 6);
        } else if (phase == ONE_THREAD) {
            rest(FIRST_CALM_TICKS);
        } else if (phase == LAST_ONE) {
            echoes.clear();
            effects.hide(DREAD);
            blows = 0;
            cut = 0;
            // Whoever is above falls, and the other one comes for revenge.
            falling = true;
            planFlip(FALSE_DEATH_TICKS);
            playScene("death", (int) (flipAt - level().getGameTime()) + SWAP_TICKS + 1, 6);
            chainChance = 0.85;
            pauseFactor = 0.5;
            sound(THREAD_SOUND, 3, 1);
            tether.snap();
        }
    }

    @Override
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
        if (!move.animation().equals("slam") || strike.shape() != Strike.Shape.CIRCLE) return;
        Telegraph.circle(impact, strike.reach() * size()).by(getBukkitLivingEntity()).aura().style(TelegraphStyle.FROST).strike(8).show();
        PlainParticles.show(getBukkitLivingEntity(), impact, viewer -> viewer.spawnParticle(Particle.SPLASH, impact.clone().add(0, 0.2, 0), 60, strike.reach() / 2, 0.2, strike.reach() / 2, 0.2));
        sound(SLAM_SOUND, 2, 1);
    }

    @Override
    protected void onBreakbarBroken() {
        super.onBreakbarBroken();
        effects.show(CRACK, CRACK_TICKS);
        sound(STAGGER_SOUND, 2.5f, 1);
    }

    @Override
    protected void onReset() {
        flipAt = 0;
        blows = 0;
        cut = 0;
        tearing = -1;
        falling = false;
        grief = 0;
        rage = 0;
        calmDown();
        frayed.clear();
        chainChance = 0.5;
        pauseFactor = 1;
        effects.hide(DREAD);
        effects.show(form().sight());
        reflect(IVA.model());
    }
}
