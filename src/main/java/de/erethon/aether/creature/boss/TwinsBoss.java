package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static de.erethon.aether.creature.boss.BossMove.Purpose.*;

/**
 * Iva and Oren, the Twice-Born. They share one thread of life, so only one of them is alive at a time, each in a world
 * of their own. First Oren fights alone and seems to die, then Iva climbs out of his reflection. After that the worlds
 * flip in the middle of their attacks, and what the dead twin has prepared strikes at that moment. Whoever is alive
 * when the thread runs out fights to the end alone.
 */
public class TwinsBoss extends ActionBoss {

    static final BossForm OREN = BossForm.of("twin_oren",
                    BossMove.of("slash", 52, 0, 6.5, 27, Strike.sweep(32, 5.6, 200, 0.42)).then(40, "backhand").often(3),
                    BossMove.of("backhand", 44, 0, 5, 9, Strike.sweep(13, 5.6, 210, 0.36)).then(26, "slam", "thrust").against(BEHIND),
                    BossMove.of("slam", 68, 0, 6.5, 33, Strike.line(37, 6.6, 2.4, 0.7), Strike.circle(38, 2.8, 5, 0.35)),
                    BossMove.of("thrust", 50, 4, 11, 23, Strike.line(25, 6.8, 1.8, 0.5)).dash(22, 27, 0.95).against(PUNISH).often(3),
                    BossMove.of("wheel", 66, 0, 5, 20, Strike.circle(27, 5.4, 0, 0.3), Strike.circle(36, 5.4, 0, 0.3), Strike.circle(44, 5.4, 0, 0.3)).dash(26, 44, 0.12).against(CROWD))
            .walks(0.9, 2.8, 7).pauses(34).staggers(90).sounds("aether:twins.oren.swing", "aether:twins.oren.hit").sight(Key.key("aether", "twins_waking")).bleeds(0xF0A43A)
            // The water always shows the world of the other one.
            .reflects(0xBFD2E6);

    static final BossForm IVA = BossForm.of("twin_iva",
                    BossMove.of("flurry", 66, 0, 5.5, 38, Strike.sweep(12, 4.6, 170, 0.16), Strike.sweep(20, 4.8, 170, 0.16), Strike.line(42, 5.2, 2.6, 0.42)).dash(10, 21, 0.14).then(52, "dash").often(3),
                    BossMove.of("snip", 58, 2, 7.5, 27, Strike.line(30, 5.8, 3, 0.62)).dash(27, 31, 0.5),
                    BossMove.of("dash", 44, 4, 15, 17, Strike.line(21, 3.4, 3, 0.28), Strike.line(23, 3.4, 3, 0.28)).dash(18, 25, 1.35).then(30, "flurry", "whirl").against(PUNISH).often(3),
                    BossMove.of("whirl", 64, 0, 4.5, 16, Strike.circle(20, 4.7, 0, 0.16), Strike.circle(30, 4.7, 0, 0.16), Strike.circle(42, 4.7, 0, 0.16)).dash(20, 44, 0.2).against(CROWD),
                    BossMove.of("needles", 50, 6, 18, 21, Strike.sweep(22, 15, 38, 0.3)))
            .walks(1.3, 2.5, 11).pauses(16).staggers(80).sounds("aether:twins.iva.swing", "aether:twins.iva.hit").sight(Key.key("aether", "twins_hollow")).reflects(0xE0301F).bleeds(0xD0202C);

    private static final Key TO_WAKING = Key.key("aether", "twins_to_waking");
    private static final Key TO_HOLLOW = Key.key("aether", "twins_to_hollow");
    private static final Key DREAD = Key.key("aether", "twins_dread");
    private static final Key CRACK = Key.key("aether", "twins_crack");
    private static final Key DREAD_SOUND = Key.key("aether", "twins.dread");
    private static final Key TEAR_SOUND = Key.key("aether", "twins.tear");
    private static final Key THREAD_SOUND = Key.key("aether", "twins.thread");
    private static final Key STAGGER_SOUND = Key.key("aether", "twins.stagger");
    private static final Key SLAM_SOUND = Key.key("aether", "twins.oren.slam");
    private static final Particle.DustOptions THREAD = new Particle.DustOptions(Color.fromRGB(0xD0202C), 1.6f);

    /** The shaders read the time of the world, and one tear of theirs lasts this long. A flip has to begin on such a tick. */
    private static final int TEAR_PERIOD = 40;
    private static final int TEAR_TICKS = 26;
    /** The other twin appears while the tear covers the middle of the picture. */
    private static final int SWAP_TICKS = 6;
    private static final int PULL_TICKS = 35;
    /** Less than the animation, even with the wait for the next tear, or he would stand up again. */
    private static final int FALSE_DEATH_TICKS = 50;
    private static final int RISE_TICKS = 84;
    private static final int CRACK_TICKS = 10;
    private static final int FLIP_EVERY = 15 * 20;
    private static final int DREAD_TICKS = 60;
    private static final int[] ECHOES_BEFORE_FLIP = {160, 115, 75};
    private static final int MOST_ECHOES = 5;
    private static final double ECHO_DAMAGE = 0.45;

    private static final int FALSE_VICTORY = 1;
    private static final int ONE_THREAD = 2;
    private static final int LAST_ONE = 3;
    private static final double OREN_ENDS = 0.7;
    private static final double IVA_ENDS = 0.45;
    private static final double THREAD_ENDS = 0.2;
    private static final Component OREN_NAME = Component.text("Oren");
    private static final Component IVA_NAME = Component.text("Iva");

    /** Time of the world at which the worlds flip, 0 while none is planned. */
    private long flipAt;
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
            case FALSE_VICTORY -> form() == OREN ? OREN_NAME : IVA_NAME;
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
        return getCurrentPhase() != FALSE_VICTORY || form() == IVA;
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        if (tearing >= 0 && ++tearing == SWAP_TICKS) swapTwins();
        if (tearing >= TEAR_TICKS) tearing = -1;
        if (flipAt == 0) return;
        if (isBreakbarBroken()) {
            // Breaking it tears up everything the other one has prepared.
            echoes.clear();
            effects.hide(DREAD);
            planFlip(FLIP_EVERY / 2);
            return;
        }
        int left = (int) (flipAt - level().getGameTime());
        if (getCurrentPhase() == ONE_THREAD) {
            for (int before : ECHOES_BEFORE_FLIP) if (left == before) prepareEchoes(fighters, left);
            if (left == DREAD_TICKS) {
                effects.show(DREAD);
                sound(DREAD_SOUND, 3, 1);
            }
            if (left == PULL_TICKS) {
                playScene("pull", PULL_TICKS + SWAP_TICKS + 1, 4);
                reflection().play("pull");
            }
        }
        if (left <= 0) flip(fighters);
    }

    private void flip(List<Player> fighters) {
        flipAt = 0;
        tearing = 0;
        effects.hide(DREAD);
        effects.hide(form().sight());
        effects.show(form() == OREN ? TO_HOLLOW : TO_WAKING, TEAR_TICKS);
        sound(TEAR_SOUND, 3, 1);
        // Without shaders the thread still has to be seen.
        Location middle = getBukkitEntity().getLocation().add(0, 3, 0);
        middle.getWorld().spawnParticle(Particle.DUST, middle, 120, 0.1, 3, 0.1, 0, THREAD);
        echoes.strike(fighters, player -> hurt(player, ECHO_DAMAGE, 0.4));
        if (getCurrentPhase() == ONE_THREAD) planFlip(FLIP_EVERY);
    }

    private void swapTwins() {
        BossForm gone = form();
        changeForm(gone == OREN ? IVA : OREN);
        // Without the thread nobody waits below any more.
        if (getCurrentPhase() == LAST_ONE) reflection().close();
        else reflect(gone.model());
        if (getCurrentPhase() == FALSE_VICTORY) {
            playScene("rise", RISE_TICKS, 0);
        } else {
            // The blow that one of them has begun is finished by the other.
            endScene();
            begin(form() == IVA ? "dash" : "slash", 0);
        }
    }

    /** @param ticks at least this long, until the next moment at which a tear can begin */
    private void planFlip(int ticks) {
        long at = level().getGameTime() + ticks;
        flipAt = at + Math.floorMod(-at, TEAR_PERIOD);
    }

    /** Oren's sword falls from outside of the circle, Iva's threads are drawn criss-cross. */
    private void prepareEchoes(List<Player> fighters, int ticks) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        boolean sword = form() == IVA;
        double length = sword ? 11 : 18;
        List<Player> targets = new ArrayList<>(fighters);
        while (targets.size() > MOST_ECHOES) targets.remove(random.nextInt(targets.size()));
        for (Player target : targets) {
            for (int i = 0; i < (sword ? 1 : 2); i++) {
                double angle = random.nextDouble(Math.PI * 2);
                Vector way = new Vector(Math.cos(angle), 0, Math.sin(angle));
                Location from = target.getLocation().subtract(way.clone().multiply(length / 2));
                echoes.lane(getBukkitLivingEntity(), from, way, length, sword ? 3.4 : 1.2, sword ? TelegraphStyle.STEEL : TelegraphStyle.BLOOD, ticks);
            }
        }
    }

    @Override
    protected void onPhaseStart(int phase) {
        if (phase == FALSE_VICTORY) {
            // He falls, and everybody believes it.
            planFlip(FALSE_DEATH_TICKS);
            playScene("death", (int) (flipAt - level().getGameTime()) + SWAP_TICKS + 1, 6);
        } else if (phase == ONE_THREAD) {
            planFlip(ECHOES_BEFORE_FLIP[0] + 1);
        } else if (phase == LAST_ONE) {
            echoes.clear();
            effects.hide(DREAD);
            flipAt = 0;
            chainChance = 0.85;
            pauseFactor = 0.5;
            sound(THREAD_SOUND, 3, 1);
            // The thread is gone, and with it the other one.
            reflection().die();
        }
    }

    @Override
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
        if (!move.animation().equals("slam") || strike.shape() != Strike.Shape.CIRCLE) return;
        impact.getWorld().spawnParticle(Particle.SPLASH, impact.clone().add(0, 0.2, 0), 60, strike.reach() / 2, 0.2, strike.reach() / 2, 0.2);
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
        tearing = -1;
        chainChance = 0.5;
        pauseFactor = 1;
        effects.hide(DREAD);
        effects.show(form().sight());
        reflect(IVA.model());
    }
}
