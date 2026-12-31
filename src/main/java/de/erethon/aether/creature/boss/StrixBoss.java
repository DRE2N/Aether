package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.StrixSettings;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.hecate.ui.BossHealthBar;
import de.erethon.hecate.ui.OmenBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static de.erethon.aether.creature.boss.StrixMoves.*;

/**
 * Strix, a giant owl that puts the players on trial. She sits on a perch where nobody can reach her and leads them through
 * three halls: in each she sets a {@link StrixTrial}, and after the first two her porcelain figures fight, see
 * {@link StrixWard}. In the end she comes down herself, see {@link StrixFinale}. Every solved riddle takes some of her
 * health, and every passed trial one of her attacks and the insignia that belongs to it.
 *
 * <p>This class knows the course of the fight and what she is wearing. What happens in a part of it is up to a
 * {@link StrixSection}, and how far the group has come is in {@link StrixProgress}, which outlives her.
 */
public class StrixBoss extends ActionBoss {

    private static final Key SCREECH = Key.key("aether", "strix.screech");
    private static final Key GAVEL_SOUND = Key.key("entity.zombie.attack_wooden_door");
    private static final Key THUNDER = Key.key("entity.lightning_bolt.impact");
    private static final Key BREAKS = Key.key("item.shield.break");
    private static final Key DOOR = Key.key("block.iron_door.close");

    private static final double VITALITY = 2;
    private static final double POSTURE = 0.12;
    /** The way in lies farther from the middle than for others. */
    private static final double SIGHT = 40;
    /** How often she attacks a second time without a pause. */
    private static final double SECOND_ATTACK = 0.75;
    /** She is wider than this, but creatures of 2 blocks or more stop short of the points of their path. */
    private static final EntityDimensions BODY = EntityDimensions.scalable(1.95f, 5);
    private static final double EYES_UP = 4.8;
    private static final double EYES_AHEAD = 1.2;

    /** What a third of what she has when she comes down is, see {@link #phaseThresholds}. */
    private static final double[] THIRDS = {0.66, 0.33};
    /** She has fallen and everybody has seen it. */
    private static final int EPILOGUE = 110;
    /** If she is gone without that, a new one may come. */
    private static final int ABANDONED = 200;
    private static final int ACTIVE_TICKS = 20;
    /** From time to time somebody comes back into the way in, or falls out of the hall. */
    private static final int LOOKS_AROUND = 20;
    private static final double GLADIATOR_RADIUS = 13;
    private static final List<Integer> FIRST_GAZE = List.of(400);
    private static final List<Integer> MORE_GAZES = List.of(300, 800);

    private final StrixSettings settings;
    private final List<AetherBaseMob> gladiators = new ArrayList<>();
    private final Map<UUID, AetherBaseMob> own = new HashMap<>();
    private final Set<UUID> group = new HashSet<>();
    private StrixRays rays;
    private StrixHalls halls;
    private StrixGaze gaze;
    private StrixNiches niches;
    private StrixProgress progress = new StrixProgress();
    private List<Player> players = List.of();
    private int hall;
    private @Nullable StrixSection section;
    private Runnable after = () -> { };
    private boolean asked;
    private boolean begun;
    /** She goes on with what an earlier fight has reached, and that is not lost if she never gets to begin. */
    private boolean recalled;
    private boolean perched = true;
    private boolean ended;
    /** What she does on her perch while nothing else happens. */
    private String rest = "perch";
    private int restsIn;

    protected StrixBoss(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        settings = StrixSettings.of(null);
    }

    public StrixBoss(NPCData data, World world) {
        this(data, world, null);
    }

    public StrixBoss(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, OWL);
        settings = StrixSettings.of(data.getCfg());
        postureShare = POSTURE / VITALITY;
        sight = SIGHT;
        chainChance = SECOND_ATTACK;
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        stayActive();
        halls = new StrixHalls(home());
        rays = new StrixRays();
        gaze = new StrixGaze(this, settings.gaze());
        niches = new StrixNiches(this, settings.guardians());
        halls.openDoor();
        waitForPlayers();
    }

    @Override
    public void tick() {
        stayActive();
        super.tick();
    }

    /**
     * The server lets creatures far away from all players rest. The halls are so large that this would stop her on her
     * perch, and with her everything she is waiting for, or one of her figures at the other wall.
     */
    private void stayActive() {
        int until = MinecraftServer.currentTick + ACTIVE_TICKS;
        activatedTick = until;
        for (AetherBaseMob mob : own.values()) mob.activatedTick = until;
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        return BODY;
    }

    @Override
    protected double vitality() {
        return VITALITY;
    }

    // -- What the parts of the fight use

    final @NotNull StrixSettings settings() {
        return settings;
    }

    final @NotNull StrixRays rays() {
        return rays;
    }

    final @NotNull StrixGaze gaze() {
        return gaze;
    }

    final @NotNull StrixNiches niches() {
        return niches;
    }

    /** Everybody who can fight right now. */
    final @NotNull List<Player> players() {
        return players;
    }

    /** Also those who have fallen. */
    final @NotNull List<Player> everybody() {
        return halls.everybody();
    }

    /** The middle of the floor of the hall she is in. */
    final @NotNull Location middle() {
        return halls.middle(hall);
    }

    final @NotNull Location eyes() {
        return getBukkitEntity().getLocation().add(facing().multiply(EYES_AHEAD)).add(0, EYES_UP, 0);
    }

    /** A sound that everybody hears equally well, wherever they stand. */
    final void play(@NotNull Key sound, float volume, float pitch) {
        for (Player player : players) player.playSound(Sound.sound(sound, Sound.Source.HOSTILE, volume, pitch), Sound.Emitter.self());
    }

    final void screech() {
        play(SCREECH, 1.4f, 1);
    }

    /**
     * Places a creature that fights on her side. It looks where the place looks, and it has to be given back to
     * {@link #dismiss}.
     */
    final <T extends AetherBaseMob> @Nullable T place(@NotNull String creature, @NotNull Class<T> type, @NotNull Location place, double health) {
        T mob = helper(creature, type, place, health);
        if (mob == null) return null;
        mob.setYRot(place.getYaw());
        mob.yBodyRot = place.getYaw();
        mob.yHeadRot = place.getYaw();
        own.put(mob.getUUID(), mob);
        if (mob instanceof ActionBoss boss) enlist(boss, this::players);
        return mob;
    }

    /** One of her creatures only fights these players, and as hard as she does. */
    final void enlist(@NotNull ActionBoss boss, @NotNull Supplier<? extends Collection<Player>> opponents) {
        boss.host(opponents, boss instanceof StrixPorcelainGladiator ? gladiatorDamage() : damageFactor());
    }

    /** What the damage of her gladiators is multiplied with. */
    final double gladiatorDamage() {
        return damageFactor() * settings.guardians().gladiatorDamage();
    }

    final void dismiss(@NotNull AetherBaseMob mob) {
        own.remove(mob.getUUID());
    }

    @Override
    public boolean owns(@NotNull org.bukkit.entity.Entity entity) {
        return own.containsKey(entity.getUniqueId());
    }

    /** A gladiator that is still standing. It waits until she comes down. */
    final void takeOver(@NotNull AetherBaseMob gladiator) {
        if (!settings.penalties().gladiators() || gladiator.isDeadOrDying() || gladiator.isRemoved()) {
            dismiss(gladiator);
            if (!gladiator.isRemoved() && !gladiator.isDeadOrDying()) gladiator.remove(Entity.RemovalReason.DISCARDED);
            return;
        }
        progress.survivors().add(new StrixProgress.Survivor(gladiator.getData().getID(), gladiator.getMaxHealth() / getMaxHealth(), gladiator.getHealth() / getMaxHealth()));
        if (gladiator instanceof StrixPorcelainGladiator duelist) duelist.duel(null, gladiatorDamage());
        gladiators.add(gladiator);
    }

    // -- On her perch

    /** Moves once and then goes back to what she was doing. */
    final void perch(@NotNull String animation, int ticks) {
        if (!perched) return;
        gesture(animation, 4);
        restsIn = ticks;
    }

    final void rest(@NotNull String animation) {
        if (animation.equals(rest)) return;
        rest = animation;
        if (perched && restsIn == 0) pose(rest, 5);
    }

    final void gavel() {
        perch("perch_gavel", GAVEL);
        scheduleMechanic(GAVEL_AT, () -> play(GAVEL_SOUND, 1.4f, 0.5f));
    }

    /** From up there it does not hurt. */
    final void gazeFromPerch() {
        if (!perched) return;
        perch("perch_gaze", GAZE);
        // Gestures are shown one tick later, and this tick is counted as well.
        gaze.begin(StrixGaze.TICKS + 2, 0);
    }

    /** A solved riddle strikes back at her. */
    final void wound(@NotNull Location from, double share) {
        progress.wound(share);
        setHealth((float) (getMaxHealth() * progress.health()));
        rays.bolt(from.clone().add(0, 1, 0), getBukkitEntity().getLocation().add(0, EYES_UP / 2, 0));
        play(THUNDER, 1.2f, 1.3f);
        getModel().getSkeleton().tint();
        perch("perch_hurt", HURT);
    }

    private void sit() {
        perched = true;
        standBy();
        hover(true);
        face(0);
        fly(StrixHalls.perch(middle()));
        rest = "perch";
        restsIn = 0;
        pose(rest, 0);
    }

    final void face(float yaw) {
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    /** In the air nothing but the fight moves her. */
    final void hover(boolean floats) {
        setNoGravity(floats);
        noPhysics = floats;
        setDeltaMovement(0, 0, 0);
        resetFallDistance();
    }

    final void fly(@NotNull Location place) {
        setDeltaMovement(0, 0, 0);
        resetFallDistance();
        setPos(place.getX(), place.getY(), place.getZ());
    }

    /** She stands on the ground below her, if she does not already. */
    final void touchDown() {
        hover(false);
        fly(halls.onFloor(hall, getBukkitEntity().getLocation()));
    }

    // -- What she wears

    private void vanish() {
        hideBones(bone -> true);
    }

    private void dress() {
        showBones(bone -> true);
        for (int i = 0; i < StrixHalls.COUNT; i++) if (progress.isPassed(i)) lose(i);
    }

    private void lose(int hall) {
        hideBones(bone -> isInsignia(bone, hall));
    }

    // -- The course of the fight

    private void next(@NotNull StrixSection next, @NotNull Runnable after) {
        if (section != null) section.close();
        section = next;
        this.after = after;
    }

    private void runSection() {
        StrixSection current = section;
        if (current == null || !current.run() || current != section) return;
        section = null;
        current.close();
        after.run();
    }

    private void waitForPlayers() {
        begun = false;
        hall = StrixHalls.LIBRARY;
        moveHome(middle());
        sit();
        vanish();
        next(new StrixArrival(this, halls), this::enter);
    }

    /** They are in, and she lands on her perch. */
    private void enter() {
        begun = true;
        halls.closeDoor();
        play(DOOR, 1.5f, 0.6f);
        bringBack();
        niches.fill(middle());
        dress();
        perch("rise", RISE);
        next(new StrixScene(this, RISE).at(RISE_SITS, this::screech), this::go);
    }

    /** Everybody goes to another hall together with her, while nobody sees it. */
    private void change() {
        next(new StrixBlink(this, () -> moveTo(progress.hall())), this::go);
    }

    private void moveTo(int next) {
        hall = next;
        begun = true;
        halls.closeDoor();
        halls.bring(everybody(), hall);
        moveHome(middle());
        dress();
        sit();
        niches.fill(middle());
        setHealth((float) (getMaxHealth() * progress.health()));
    }

    /** Begins whatever the group has reached. */
    private void go() {
        if (progress.hall() != hall) {
            change();
            return;
        }
        switch (progress.step()) {
            case TRIAL -> {
                StrixTrial trial = switch (hall) {
                    case StrixHalls.LIBRARY -> new StrixDictation(this);
                    case StrixHalls.COURT -> new StrixScales(this);
                    default -> new StrixGames(this);
                };
                next(trial, () -> judge(trial.passed()));
            }
            case GUARDIANS -> next(ward(), () -> {
                progress.reach(hall + 1, StrixProgress.Step.TRIAL);
                go();
            });
            case FINALE -> {
                if (gladiators.isEmpty()) callBack();
                next(new StrixFinale(this, progress), () -> { });
            }
        }
    }

    /** The group has fallen in the finale, and those who were still standing then are gone as well. */
    private void callBack() {
        List<StrixProgress.Survivor> survivors = progress.survivors();
        for (int i = 0; i < survivors.size(); i++) {
            StrixProgress.Survivor survivor = survivors.get(i);
            Location place = StrixHalls.at(middle(), StrixHalls.PLACES.get(i % StrixHalls.PLACES.size()), GLADIATOR_RADIUS);
            StrixPorcelainGladiator gladiator = place(survivor.creature(), StrixPorcelainGladiator.class, place, survivor.most());
            if (gladiator == null) continue;
            gladiator.setHealth((float) (getMaxHealth() * survivor.left()));
            gladiator.duel(null, gladiatorDamage());
            gladiators.add(gladiator);
        }
    }

    private StrixWard ward() {
        boolean lost = progress.isLost(hall);
        if (hall == StrixHalls.LIBRARY) return new StrixWard(this, List.of(StrixHalls.BAILIFF), FIRST_GAZE, lost && settings.penalties().ink() ? StrixWard.Handicap.INK : StrixWard.Handicap.NONE);
        return new StrixWard(this, List.of(StrixHalls.BAILIFF, StrixHalls.FIGURINE), MORE_GAZES, lost && settings.penalties().chains() ? StrixWard.Handicap.CHAINS : StrixWard.Handicap.NONE);
    }

    private void judge(boolean passed) {
        int judged = hall;
        progress.judge(passed);
        // Whoever falls from here on does not have to do it again.
        progress.reach(hall, hall == StrixHalls.ARENA ? StrixProgress.Step.FINALE : StrixProgress.Step.GUARDIANS);
        StrixScene scene = new StrixScene(this, passed ? SHATTER : SCORN);
        if (passed) scene.at(SHATTER_AT, () -> {
            lose(judged);
            screech();
            play(BREAKS, 1.6f, 0.7f);
        });
        perch(passed ? "perch_shatter" : "perch_scorn", passed ? SHATTER : SCORN);
        scene.says(Component.translatable(passed ? "aether.strix.passed" : "aether.strix.lost"), passed ? OmenBar.Mood.DONE : OmenBar.Mood.DANGER);
        next(scene, this::go);
    }

    /** She stands in the arena and can be hurt from now on. */
    final void fight() {
        perched = false;
        double health = getHealth() / getMaxHealth();
        resetFight();
        phaseThresholds = new double[]{THIRDS[0] * health, THIRDS[1] * health};
        endScene();
        for (AetherBaseMob gladiator : gladiators) if (gladiator instanceof StrixPorcelainGladiator duelist) duelist.release(this::players, gladiatorDamage());
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        players = fighters;
        for (Player player : fighters) group.add(player.getUniqueId());
        if (!asked) recall();
        omen.hide();
        if (begun && tickCount % LOOKS_AROUND == 0) bringBack();
        runSection();
        rays.tick();
        gaze.tick(fighters);
        if (perched) stay();
    }

    /** A group that has just lost goes on where it was. */
    private void recall() {
        asked = true;
        StrixProgress before = StrixProgress.recall(halls.middle(StrixHalls.LIBRARY), group);
        if (before == null) return;
        progress = before;
        recalled = true;
        setHealth((float) (getMaxHealth() * progress.health()));
        if (progress.hall() != StrixHalls.LIBRARY) change();
    }

    private void bringBack() {
        halls.bring(everybody().stream().filter(player -> !halls.isIn(hall, player.getLocation())).toList(), hall);
    }

    private void stay() {
        if (!(section instanceof StrixFinale)) fly(StrixHalls.perch(middle()));
        if (restsIn > 0 && --restsIn == 0) pose(rest, 5);
    }

    // -- Her own attacks

    private @Nullable StrixFinale finale() {
        return section instanceof StrixFinale finale ? finale : null;
    }

    final boolean isFree() {
        return !isAttacking() && !isInScene() && !isBreakbarBroken();
    }

    @Override
    protected @Nullable String nextMove(double distance) {
        return finale() == null ? null : finale().nextMove();
    }

    @Override
    protected @Nullable String nextInChain(@NotNull BossMove move, double distance) {
        return finale() == null ? null : finale().nextInChain(move, distance);
    }

    /** What she does from her perch is as strong as it says, and in the finale she lets go. */
    @Override
    protected double strength(double share) {
        return finale() == null ? share : settings.finale().hit(share, damageFactor());
    }

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        if (finale() != null) finale().onMove(move.animation(), frame);
    }

    @Override
    protected void onPhaseStart(int phase) {
        super.onPhaseStart(phase);
        if (finale() != null) finale().onPhase();
    }

    @Override
    protected void onBreakbarBroken() {
        super.onBreakbarBroken();
        if (finale() != null) finale().onBreak();
    }

    @Override
    protected int marksAhead() {
        return finale() != null && finale().isDark() ? StrixFinale.DARK_AHEAD : super.marksAhead();
    }

    @Override
    protected boolean canBeBroken() {
        return !perched;
    }

    @Override
    public double breakbarShare() {
        return perched ? BossHealthBar.NOTHING_TO_BREAK : super.breakbarShare();
    }

    @Override
    public boolean isBarShown() {
        return begun;
    }

    // -- Beginning and end

    @Override
    protected void onNobodyLeft() {
        players = List.of();
    }

    private void stopEverything() {
        if (section != null) section.close();
        section = null;
        gaze.clear();
        rays.clear();
        niches.clear();
        dismissGladiators();
        halls.openDoor();
    }

    private void dismissGladiators() {
        for (AetherBaseMob gladiator : gladiators) {
            dismiss(gladiator);
            if (!gladiator.isRemoved()) gladiator.remove(Entity.RemovalReason.DISCARDED);
        }
        gladiators.clear();
    }

    @Override
    protected void onReset() {
        stopEverything();
        progress = new StrixProgress();
        group.clear();
        phaseThresholds = new double[0];
        waitForPlayers();
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (isDeadOrDying()) end(true);
    }

    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        super.onRemoval(reason);
        end(false);
    }

    private void end(boolean defeated) {
        if (ended || halls == null) return;
        ended = true;
        stopEverything();
        if (gaze != null) gaze.close();
        Location library = halls.middle(StrixHalls.LIBRARY);
        if (defeated) StrixProgress.forget(library);
        else if (begun || recalled) progress.remember(library, group);
        StrixEpilogue.begin(halls, defeated ? EPILOGUE : ABANDONED);
    }

    // -- For testing

    /**
     * Knows the trials "library", "court" and "arena", the fights against her figures "bailiff" and "pair", and "finale",
     * "finale_won" and "finale_lost". In a trial "solve" and "fail" decide the round. "gaze", "dive", "blink" and "skip",
     * which ends the current part, work wherever they make sense, and on the ground all of her moves do.
     */
    @Override
    public boolean rehearse(@NotNull String part) {
        switch (part) {
            case "library" -> jump(StrixHalls.LIBRARY, StrixProgress.Step.TRIAL);
            case "court" -> jump(StrixHalls.COURT, StrixProgress.Step.TRIAL);
            case "arena" -> jump(StrixHalls.ARENA, StrixProgress.Step.TRIAL);
            case "bailiff" -> jump(StrixHalls.LIBRARY, StrixProgress.Step.GUARDIANS);
            case "pair" -> jump(StrixHalls.COURT, StrixProgress.Step.GUARDIANS);
            case "finale" -> jump(StrixHalls.ARENA, StrixProgress.Step.FINALE);
            case "finale_won", "finale_lost" -> {
                boolean won = part.equals("finale_won");
                progress = StrixProgress.after(won, 3 * settings.trials().roundDamage());
                if (!won) progress.survivors().add(new StrixProgress.Survivor("Strix_Murmillo", settings.guardians().gladiatorHealth(), settings.guardians().gladiatorHealth() / 2));
                jump(StrixHalls.ARENA, StrixProgress.Step.FINALE);
            }
            case "solve", "fail" -> {
                if (!(section instanceof StrixTrial trial)) return false;
                trial.settle(part.equals("solve"));
            }
            case "blink" -> {
                if (!begun || !perched) return false;
                change();
            }
            case "skip" -> {
                if (section == null || section instanceof StrixFinale) return false;
                skip();
            }
            case "dive" -> {
                if (perched || finale() == null) return false;
                finale().dive();
            }
            case "gaze" -> {
                if (!perched) return super.rehearse(part);
                gazeFromPerch();
            }
            default -> {
                return !perched && super.rehearse(part);
            }
        }
        return true;
    }

    private void jump(int hall, StrixProgress.Step step) {
        asked = true;
        resetFight();
        phaseThresholds = new double[0];
        gaze.clear();
        dismissGladiators();
        progress.reach(hall, step);
        change();
    }

    private void skip() {
        StrixSection skipped = section;
        section = null;
        skipped.close();
        after.run();
    }
}
