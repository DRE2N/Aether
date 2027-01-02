package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.aether.combat.BlowWarnings;
import de.erethon.aether.combat.HelperStats;
import de.erethon.aether.combat.MobSettings;
import de.erethon.aether.combat.MobSettingsRegistry;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.aether.qxl.QxlMobSpawner;
import de.erethon.hecate.ui.BossHealthBar;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.papyrus.combat.CombatContext;
import de.erethon.papyrus.combat.CombatSource;
import de.erethon.papyrus.PDamageType;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * A boss that fights with its body. Its attacks are animations of its model, they hit in the frames in which the weapon
 * passes, and they are chosen by what the players do. Every hit wears down its posture, most of all right after its own
 * attacks, until it kneels.
 *
 * <p>A new boss needs a {@link BossForm} for each of its bodies and {@link #phaseThresholds}. What makes it special goes
 * into {@link #onFight}, {@link #onPhaseStart} and {@link #onStrike}. {@link #playScene} takes it out of the fight for a
 * moment, {@link #changeForm} gives it another body, {@link #effects}, {@link #echoes} and
 * {@link #omen} belong to its fight. A move that has to come at a certain time is named by {@link #nextMove}.
 *
 * <p>In the world it fights whoever comes near and starts again when everybody is gone. A dungeon takes it over with
 * {@link #host}.
 */
public abstract class ActionBoss extends AbstractAetherBoss {

    private static final double CLOSE = 5;
    private static final double REACH_UP = 3;
    private static final int RETARGET_TICKS = 100;
    private static final int GIVE_UP_TICKS = 200;
    private static final int AWAKE_TICKS = 20;
    /** Ticks before a blow at which its sound begins. */
    private static final int SWING_AHEAD = 3;
    /** Hits after its own attack count for more. */
    private static final double OPENING_FACTOR = 1.6;
    private static final int POSTURE_HOLDS_TICKS = 60;
    private static final double POSTURE_BACK = 0.35;
    protected static final int LASH_TICKS = 6;
    private static final int PAUSE_AFTER_STAGGER = 12;
    /** Rounding must not leave it above the health at which the next part begins. */
    private static final double JUST_BELOW = 0.9999;
    /** A wall this close leaves it no way out. */
    private static final double WALL = 2.2;
    /** A move that follows another one can begin that much farther away than it usually would. */
    private static final double CHAIN_SLACK = 2;
    private static final double HURRY = 1.6;
    private static final int LOOK_TICKS = 10;
    private static final double LOOK_MARGIN = 48;
    /** How far in front of its middle a dash runs into somebody. */
    private static final double SHOULDER = 1;

    protected final ScreenEffects effects = new ScreenEffects();
    protected final Echoes echoes = new Echoes();
    private final Pursuit pursuit = new Pursuit();
    protected final Omen omen = new Omen(Aether.getInstance().getConfig().getBoolean("bossHints", false));
    protected final Tether tether = new Tether();
    private final List<Tether> lashes = new ArrayList<>();
    private final Reflection reflection = new Reflection();
    /** How far from its home it fights, in blocks. */
    protected double sight = 32;
    private List<Player> nearHome = List.of();
    private int lookAgainAt;
    /** Share of its health that breaks its posture if it all comes at once, before {@link Posture} makes that harder. */
    protected double postureShare = 0.09;
    /** How likely it goes on with another move where one may follow. */
    protected double chainChance = 0.5;
    /** Ticks after getting up in which nothing wears down its posture, so that it can always strike back. */
    protected int steadyTicks = 60;
    /** Multiplies the pauses between its attacks. */
    protected double pauseFactor = 1;

    private final MoveChooser chooser = new MoveChooser(ThreadLocalRandom.current());
    private final BossForm firstForm;
    private final BlowMarks marks;
    /** Whoever the dash of this move has run into. */
    private final Set<UUID> trampled = new HashSet<>();
    private BossForm form;
    private @Nullable Location home;
    private @Nullable Supplier<? extends Collection<Player>> hostedPlayers;
    private double damageFactor = 1;
    private int hostedGroup;
    private @Nullable Player prey;
    private @Nullable BossMove move;
    private int moveTick;
    private int pause = 40;
    private int preyTicks;
    private int alone;
    private int sinceHit;
    private int scene;
    private int steady;
    private final Posture posture = new Posture();
    private final Chronicle chronicle = new Chronicle(this);
    /** What it is hurting somebody with in this very moment. */
    private @Nullable String attack;
    /** Share of its health that stops what it is doing in a scene, or 0 if nothing can. */
    private double stopShare;
    private double stopSturdiness;
    private double stopped;
    private boolean hurting;
    /** Tick of its life at which a move can come again. */
    private final Map<String, Integer> rested = new HashMap<>();
    private @Nullable Location errand;
    private int errandLeft;
    private @Nullable Runnable arrived;

    protected ActionBoss(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        firstForm = null;
        marks = new BlowMarks(BlowWarnings.NONE, this::showsMarksTo, this::marksAhead);
    }

    /** @param form its first body, whose model has to be the modelId of the creature */
    protected ActionBoss(NPCData data, World world, Integer overrideLevel, BossForm form) {
        super(data, world, overrideLevel);
        this.firstForm = form;
        marks = new BlowMarks(BlowWarnings.of(data.getCfg()), this::showsMarksTo, this::marksAhead);
        this.form = form;
        setBreakbarMax(100);
        setupBossBar(data.getDisplayName());
        showDefianceBar();
    }

    /** As large as its model, or shots at its chest and its head would go through. */
    @Override
    protected AABB hitBox(Vec3 place, AABB body) {
        return modelBox(place, body);
    }

    // -- For bosses

    /** Called every tick while somebody fights it, also during a scene and while it kneels. */
    protected void onFight(@NotNull List<Player> fighters) {
    }

    /**
     * A blow passes.
     *
     * @param impact middle of the area for circles, otherwise where the boss stands
     */
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
    }

    /** Called for every frame of a move, before its blows. 0 is the first one. */
    protected void onMove(@NotNull BossMove move, int frame) {
    }

    /** A blow of a move has hurt somebody, and was not dodged. */
    protected void onHit(@NotNull BossMove move, @NotNull Player player) {
    }

    /**
     * What it does next, for moves that must not be left to chance.
     *
     * @param distance to its target, as if the model had its normal size
     * @return one of the moves of its form, or null to choose what fits
     */
    protected @Nullable String nextMove(double distance) {
        return null;
    }

    /**
     * What it goes on with, asked in the frame from which on something can follow, see {@link BossMove#then}.
     *
     * @param distance to its target, as if the model had its normal size
     * @return one of the moves of its form, or null to pause first
     */
    protected @Nullable String nextInChain(@NotNull BossMove move, double distance) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (move.next().isEmpty() || random.nextDouble() >= chainChance) return null;
        BossMove next = form.move(move.next().get(random.nextInt(move.next().size())));
        return next.isIn(getCurrentPhase()) && distance <= next.far() + CHAIN_SLACK ? next.animation() : null;
    }

    /**
     * What one of its attacks takes, as a share of the full health of a player before armor. That is in its file below
     * {@link MobSettings#DAMAGE}. Only {@link #damageFactor} and {@link #strength} change it, and both are usually 1.
     *
     * @param attack one of {@link MobSettings.Builder#attack}. Moves with strikes are called like their animation
     */
    protected final double damageOf(@NotNull String attack) {
        return MobSettingsRegistry.of(getClass()).damage(data == null ? null : data.getCfg(), attack);
    }

    /** Multiplies what it takes right now, for a boss that can be set to strike harder in a part of its fight. */
    protected double strength() {
        return 1;
    }

    /** Everybody is gone and it is about to start again. */
    protected void onReset() {
    }

    public final @NotNull BossForm form() {
        return form;
    }

    /** Gives it another body at once and ends what it was doing. */
    protected final void changeForm(@NotNull BossForm next) {
        effects.hide(form.sight());
        effects.show(next.sight());
        form = next;
        endMove();
        swapModel(next.model());
        prepareModel();
    }

    /** Lets another body hang below the ground at its feet and go wherever it goes. Only seen where the ground is clear. */
    protected final void reflect(@NotNull String model) {
        if (home != null) reflection.show(model, home, size());
    }

    protected final @NotNull Reflection reflection() {
        return reflection;
    }

    /** For these ticks it does nothing but play the animation, and nobody can hurt it. */
    protected final void playScene(@NotNull String animation, int ticks, int fade) {
        standBy();
        gesture(animation, fade);
        scene = ticks;
    }

    /** From now on it does nothing by itself and nobody can hurt it, until {@link #endScene} or another scene. */
    protected final void standBy() {
        cannotBeStopped();
        endMove();
        recoverFromBreak();
        errand = null;
        getNavigation().stop();
        scene = Integer.MAX_VALUE;
    }

    /** Only plays an animation, without any effect on the fight. */
    protected final void gesture(@NotNull String animation, int fade) {
        getModel().getAnimationComponent().playAnimation(animation, false, fade);
    }

    /** Takes a pose and holds it until another animation begins. */
    protected final void pose(@NotNull String animation, int fade) {
        getModel().getAnimationComponent().playAnimation(animation, true, fade);
    }

    /**
     * It goes there instead of attacking, and can be hurt and broken on its way.
     *
     * @param ticks after that it is there, even if something stood in its way
     */
    protected final void walkTo(@NotNull Location goal, int ticks, @NotNull Runnable arrived) {
        errand = goal.clone();
        errandLeft = ticks;
        this.arrived = arrived;
    }

    /** To be called every tick for as long as it should go there. It keeps attacking, unlike with {@link #walkTo}. */
    protected final void stroll(@NotNull Location goal, double speed) {
        pursuit.walkTo(this, goal.getX(), goal.getY(), goal.getZ(), speed);
    }

    /** Whether another entity belongs to its fight, so that hurting it counts like hurting the boss. */
    public boolean owns(@NotNull org.bukkit.entity.Entity entity) {
        return false;
    }

    /** Whether a wall is so close that it cannot get away from whoever stands around it. */
    protected boolean isCornered() {
        Location middle = getBukkitEntity().getLocation().add(0, 1.5, 0);
        for (int side = 0; side < 8; side++) {
            Vector way = new Vector(1, 0, 0).rotateAroundY(side * Math.PI / 4);
            if (middle.getWorld().rayTraceBlocks(middle, way, WALL * size(), FluidCollisionMode.NEVER, true) != null) return true;
        }
        return false;
    }

    /**
     * A scene in which it can be hurt, with a bar of its own. Whoever empties that in time breaks the boss, even if
     * it has just got up, and {@link #onStopped} is called.
     *
     * @param share how much of its health that takes. Control skills help.
     */
    protected final void playStoppableScene(@NotNull String animation, int ticks, int fade, double share) {
        playStoppableScene(animation, ticks, fade, share, 1);
    }

    /** @param sturdiness how many times the usual points of control it takes to stop it without any damage */
    protected final void playStoppableScene(@NotNull String animation, int ticks, int fade, double share, double sturdiness) {
        playScene(animation, ticks, fade);
        chronicle.sceneBegins(animation);
        stopShare = share;
        stopSturdiness = sturdiness;
        stopped = 0;
    }

    /** From now on nothing stops the scene any more, and nobody can hurt it. */
    protected final void cannotBeStopped() {
        stopShare = 0;
        chronicle.sceneCompleted();
    }

    /** Somebody has broken it in a scene made for that. */
    protected void onStopped() {
    }

    /** Whether it also kneels when somebody stops the scene. */
    protected boolean breaksWhenStopped() {
        return true;
    }

    private void stop(double part) {
        stopped += part;
        if (stopped < 1) return;
        chronicle.sceneStopped();
        endScene();
        steady = 0;
        if (breaksWhenStopped()) breakBreakbar();
        onStopped();
    }

    /** A tight thread shoots from one place to another and snaps right away. */
    protected final void lash(@NotNull Location from, @NotNull Location to) {
        Tether lash = new Tether();
        lash.hold(from, to, 0, true);
        lash.pluck(LASH_TICKS);
        lashes.add(lash);
    }

    /** One more thread, which disappears with the boss. It has to be held in the same tick. */
    protected final @NotNull Tether thread() {
        return thread(new Tether());
    }

    /** The same for a thread of another kind. */
    protected final @NotNull Tether thread(@NotNull Tether thread) {
        lashes.add(thread);
        return thread;
    }

    /** It does not attack for at least that many ticks, but it moves. */
    protected final void holdBack(int ticks) {
        endMove();
        pause = Math.max(pause, ticks);
    }

    /** From now on it is after this player, until it chooses somebody else. */
    protected final void chase(@NotNull Player player) {
        prey = player;
        preyTicks = 0;
    }

    /** Who it is after right now, or null if it has not chosen anybody yet. */
    protected final @Nullable Player prey() {
        return prey;
    }

    protected final boolean isAttacking() {
        return move != null;
    }

    /** Where it stood when the fight began. */
    protected final @NotNull Location home() {
        return home.clone();
    }

    /** From now on its fight takes place somewhere else. It does not go there by itself. */
    protected final void moveHome(@NotNull Location home) {
        this.home = home.clone();
    }

    protected final boolean isInScene() {
        return scene > 0;
    }

    protected final void endScene() {
        cannotBeStopped();
        scene = 0;
    }

    /** Begins one of the moves of its form, no matter what it is doing. */
    protected final void begin(@NotNull String animation, int fade) {
        begin(form.move(animation), fade);
    }

    /**
     * For testing: skips to a part of the fight, begins one of the moves of the body it has now, or breaks its posture with
     * "stagger".
     *
     * @return whether it knows that part or move
     */
    public boolean rehearse(@NotNull String part) {
        if (part.equals("stagger")) {
            breakBreakbar();
            return true;
        }
        if (form.moves().stream().noneMatch(known -> known.animation().equals(part))) return false;
        begin(part, 5);
        return true;
    }

    /**
     * @param attack one of {@link MobSettings.Builder#attack}, which also says how much it takes
     * @return whether it landed
     */
    protected final boolean hurt(@NotNull Player player, @NotNull String attack, double push) {
        return hurt(player, attack, damageOf(attack), push);
    }

    /** @return whether it landed */
    protected final boolean hurt(@NotNull Player player, @NotNull String attack, double push, @NotNull PDamageType type) {
        return hurt(player, attack, damageOf(attack), push, type);
    }

    /** @return whether it landed */
    protected final boolean hurt(@NotNull Player player, @NotNull String attack, double share, double push) {
        return hurt(player, attack, share, push, PDamageType.PHYSICAL);
    }

    /**
     * @param attack what statistics call it
     * @param share  of the full health of the player
     * @return whether it landed
     */
    protected final boolean hurt(@NotNull Player player, @NotNull String attack, double share, double push, @NotNull PDamageType type) {
        // Whoever rolled through it is not thrown away either.
        if (!nip(player, attack, share, type)) return false;
        Vector away = player.getLocation().toVector().subtract(getBukkitEntity().getLocation().toVector()).setY(0);
        if (away.lengthSquared() > 0.01) player.setVelocity(away.normalize().multiply(push).setY(0.25));
        if (form.hit() != null) player.getWorld().playSound(Sound.sound(form.hit(), Sound.Source.HOSTILE, 1.2f, 1), player);
        return true;
    }

    /**
     * Damage that neither throws anybody away nor sounds like a blow.
     *
     * @return whether it landed
     */
    protected final boolean nip(@NotNull Player player, @NotNull String attack) {
        return nip(player, attack, damageOf(attack));
    }

    /** @return whether it landed */
    protected final boolean nip(@NotNull Player player, @NotNull String attack, double share) {
        return nip(player, attack, share, PDamageType.PHYSICAL);
    }

    private boolean nip(Player player, String attack, double share, PDamageType type) {
        var health = player.getAttribute(Attribute.MAX_HEALTH);
        return health != null && land(player, attack, health.getValue() * share * strength() * damageFactor(), type);
    }

    private boolean land(Player player, String attack, double amount, PDamageType type) {
        double before = player.getHealth();
        // Whoever is hurt can strike back at once, and then it hurts somebody again.
        String outer = this.attack;
        this.attack = attack;
        try {
            player.damage(amount, getBukkitLivingEntity(), type);
        } finally {
            this.attack = outer;
        }
        return player.getHealth() < before;
    }

    @Override
    public @Nullable String currentAttack() {
        return attack;
    }

    /**
     * Magic of the boss. Unlike its blows it always counts, also right after another hit, and magic resistance helps.
     *
     * @param attack one of {@link MobSettings.Builder#attack}
     * @return whether it landed
     */
    protected final boolean enchant(@NotNull Player player, @NotNull String attack) {
        var health = player.getAttribute(Attribute.MAX_HEALTH);
        return health != null && enchantBy(player, attack, health.getValue() * damageOf(attack) * strength() * damageFactor());
    }

    /** The same with an amount of damage that somebody else has set. */
    protected final boolean enchantBy(@NotNull Player player, @NotNull String attack, double amount) {
        if (amount <= 0) return false;
        try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.inferred(CombatSource.Type.SPELL, getClass()))) {
            return land(player, attack, amount, PDamageType.MAGIC);
        }
    }

    /**
     * Places a creature that belongs to its fight. It has to be removed with the boss, and {@link #owns} has to know it.
     *
     * @param stats its health is a share of that of the boss. Its damage only counts for a
     *              {@link BossHelper}, others have to ask for it
     * @return null if there is no such creature, and then it fights without it
     */
    protected final <T extends AetherBaseMob> @Nullable T helper(@NotNull String creature, @NotNull Class<T> type, @NotNull Location place, @NotNull HelperStats stats) {
        NPCData data = Aether.getInstance().getCreatureManager().getByID(creature);
        if (data == null) {
            Aether.log(getClass().getSimpleName() + " has no " + creature + ", so it fights without it.");
            return null;
        }
        try {
            AetherBaseMob mob = QxlMobSpawner.create(data, place, mobLevel);
            if (!type.isInstance(mob)) throw new IllegalStateException(creature + " has to be a " + type.getSimpleName());
            mob.setEncounterMob(true);
            mob.setSize(stats.size());
            if (mob instanceof BossHelper helper) helper.strikesWith(stats.damage());
            mob.addToWorld();
            LivingEntity entity = mob.getBukkitLivingEntity();
            AttributeInstance most = entity.getAttribute(Attribute.MAX_HEALTH);
            most.setBaseValue(getMaxHealth() * stats.health());
            entity.setHealth(most.getValue());
            chronicle.helper(mob, creature);
            return type.cast(mob);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            Aether.log("Could not place " + creature + ": " + exception);
            return null;
        }
    }

    protected final void sound(@NotNull Key sound, float volume, float pitch) {
        getBukkitEntity().getWorld().playSound(Sound.sound(sound, Sound.Source.HOSTILE, volume, pitch), getX(), getY() + 1.5, getZ());
    }

    /** A sound that all of them hear equally well, wherever they stand. */
    protected static void play(@NotNull Collection<Player> listeners, @NotNull Key sound, float volume, float pitch) {
        for (Player player : listeners) player.playSound(Sound.sound(sound, Sound.Source.HOSTILE, volume, pitch), Sound.Emitter.self());
    }

    protected final Vector facing() {
        double yaw = Math.toRadians(getYRot());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** All distances of moves are for a model in its normal size, and grow with it. */
    @Override
    public final double size() {
        return getModel().getScaleModifier();
    }

    /** @return the distance in blocks if the model had its normal size */
    protected final double distance(@NotNull Player player) {
        return Math.hypot(player.getX() - getX(), player.getZ() - getZ()) / size();
    }

    /** It can be broken as easily as at first. Overriding it has to call this. */
    @Override
    protected void onPhaseStart(int phase) {
        posture.reset();
        chronicle.phase();
    }

    // -- For whoever runs the fight

    /**
     * Hands the fight to somebody else, such as a dungeon. They say who takes part, show the health and clean up.
     *
     * @param damage multiplies the damage of all of its attacks
     */
    public final void host(@NotNull Supplier<? extends Collection<Player>> players, double damage) {
        host(players, damage, 0);
    }

    /**
     * @param group how many players its health has been made for, no matter who has left since then. 0 if nobody knows
     * @see #host(Supplier, double)
     */
    public final void host(@NotNull Supplier<? extends Collection<Player>> players, double damage, int group) {
        hostedPlayers = players;
        hostedGroup = group;
        damageFactor = damage;
        hideBossBar();
    }

    /** Whether the control skills of somebody count at all. */
    public boolean canBeControlledBy(@NotNull LivingEntity actor) {
        return true;
    }

    /** @return whether control skills wear it down right now */
    public final boolean onControl(double pressure) {
        if (isBreakbarBroken() || isDeadOrDying()) return false;
        if (stopShare > 0) {
            double part = pressure / (stopSturdiness * Posture.controlToStop(fighters().size(), hostedPlayers != null));
            chronicle.controlled(part);
            stop(part);
            return true;
        }
        if (scene > 0 || steady > 0 || !canBeBroken()) return false;
        sinceHit = 0;
        damageBreakbar(100 * pressure / Posture.controlToBreak(fighters().size()));
        return true;
    }

    /** How many players its health has been made for, or 0 if {@link #host} does not know. */
    protected final int hostedGroup() {
        return hostedGroup;
    }

    /**
     * What all of its damage is multiplied with, also that of creatures that fight on its side: what {@link #host} has been told,
     * which is 1 in the world, and {@link MobSettings#MULTIPLIER} in its file.
     */
    protected final double damageFactor() {
        return damageFactor * MobSettingsRegistry.of(getClass()).multiplier(data == null ? null : data.getCfg());
    }

    /** How many ticks before a blow its mark appears, see {@link BlowWarnings}. */
    protected int marksAhead() {
        return BlowMarks.AHEAD;
    }

    /** Whether its posture can be worn down at all right now. */
    protected boolean canBeBroken() {
        return true;
    }

    // -- The fight

    @Override
    public void addToWorld() {
        super.addToWorld();
        // It decides for itself, and the usual goals would walk it out of its attacks.
        clearAllAIGoals();
        home = getBukkitEntity().getLocation();
        prepareModel();
        effects.show(form.sight());
        if (getModel().hasAnimation("rise")) playScene("rise", riseTicks(), 0);
    }

    /** Length of the animation with which it appears, if it has one called rise. */
    protected int riseTicks() {
        return 84;
    }

    private void prepareModel() {
        getModel().setTickedByOwner(true);
        getModel().getSkeleton().setTintStrength(0.65f);
    }

    /** Called every tick in which there is nobody to fight, instead of the rest of the fight. */
    protected void onNobodyLeft() {
    }

    @Override
    public void tick() {
        super.tick();
        if (isDeadOrDying() || isRemoved() || home == null) return;
        reflection.tick(getBukkitEntity().getLocation(), home.getY());
        List<Player> fighters = fighters();
        if (fighters.isEmpty()) {
            onNobodyLeft();
            effects.tick(fighters);
            omen.tick(fighters);
            tickThreads();
            // The server lets it rest as soon as everybody is far away. Then it would never start again, and keep its wounds.
            if (alone < GIVE_UP_TICKS) activatedTick = MinecraftServer.currentTick + AWAKE_TICKS;
            if (++alone == GIVE_UP_TICKS && hostedPlayers == null) startAgain();
            return;
        }
        alone = 0;
        chronicle.tick(fighters);
        if (++sinceHit > POSTURE_HOLDS_TICKS) recoverBreakbar(POSTURE_BACK);
        onFight(fighters);
        // A scene does not use up the time it has to strike back.
        if (steady > 0 && scene == 0) steady--;
        if (scene > 0) {
            if (--scene == 0) cannotBeStopped();
        } else if (move != null && !isBreakbarBroken()) tickMove(fighters);
        else if (!isBreakbarBroken()) hunt(fighters);
        effects.tick(fighters);
        omen.tick(fighters);
        tickThreads();
    }

    private void tickThreads() {
        tether.tick();
        lashes.forEach(Tether::tick);
        lashes.removeIf(Tether::isGone);
    }

    private void hunt(List<Player> fighters) {
        if (errand != null) {
            runErrand();
            return;
        }
        if (prey == null || !fighters.contains(prey) || ++preyTicks > RETARGET_TICKS) choosePrey(fighters);
        turnTo(prey, form.turning() * 1.5f);
        double distance = distance(prey);
        if (distance > form.distance()) pursuit.follow(this, ((CraftPlayer) prey).getHandle(), form.speed());
        else getNavigation().stop();
        if (--pause > 0) return;
        String wanted = nextMove(distance);
        if (wanted != null) {
            begin(form.move(wanted), 5);
            return;
        }
        int crowd = 0;
        boolean behind = false;
        for (Player fighter : fighters) {
            if (distance(fighter) > CLOSE) continue;
            crowd++;
            behind |= fighter.getLocation().toVector().subtract(getBukkitEntity().getLocation().toVector()).setY(0).dot(facing()) < -0.5;
        }
        List<BossMove> possible = form.moves(getCurrentPhase()).stream().filter(this::isRested).toList();
        BossMove chosen = chooser.choose(possible, new MoveChooser.Situation(distance, behind, crowd, prey.hasActiveItem(),
                possible.stream().anyMatch(candidate -> candidate.purpose() == BossMove.Purpose.CORNERED) && isCornered()));
        if (chosen != null) begin(chosen, 5);
    }

    private boolean isRested(BossMove candidate) {
        return tickCount >= rested.getOrDefault(candidate.animation(), 0);
    }

    /** @return whether a move of its form may come again */
    protected final boolean isRested(@NotNull String animation) {
        return isRested(form.move(animation));
    }

    private void runErrand() {
        double away = Math.hypot(errand.getX() - getX(), errand.getZ() - getZ());
        if (away > 1 && --errandLeft > 0) {
            turnTo(errand.getX(), errand.getZ(), form.turning() * 1.5f);
            stroll(errand, form.speed() * HURRY);
            return;
        }
        getNavigation().stop();
        setPos(errand.getX(), errand.getY(), errand.getZ());
        errand = null;
        arrived.run();
    }

    /** Mostly whoever is closest, but nobody is safe because somebody else stands in front. */
    private void choosePrey(List<Player> fighters) {
        preyTicks = 0;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        prey = random.nextInt(3) == 0 ? fighters.get(random.nextInt(fighters.size())) : fighters.stream().min(Comparator.comparingDouble(this::distance)).orElseThrow();
    }

    private void begin(BossMove chosen, int fade) {
        endMove();
        move = chosen;
        moveTick = 0;
        if (chosen.rest() > 0) rested.put(chosen.animation(), tickCount + chosen.rest());
        getNavigation().stop();
        getModel().getAnimationComponent().playAnimation(chosen.animation(), false, fade);
    }

    private void endMove() {
        move = null;
        marks.clear();
        trampled.clear();
    }

    private void tickMove(List<Player> fighters) {
        // The model shows frame 0 one tick after the animation has begun, and this counts the frame that it shows now.
        int frame = moveTick++;
        BossMove current = move;
        boolean hasPrey = prey != null && fighters.contains(prey);
        if (current.turnsAt(frame)) {
            if (current.isHomewards()) turnTo(home.getX(), home.getZ(), form.turning() * 2);
            else if (hasPrey) turnTo(prey, form.turning());
        }
        BossMove.Dash dash = current.dash();
        if (dash != null && frame >= dash.from() && frame < dash.to()) {
            Vector way = facing().multiply(dash.speed() * size());
            setDeltaMovement(way.getX(), getDeltaMovement().y, way.getZ());
            if (current.isTrampling()) trample(current, frame, fighters);
        } else if (dash != null && frame == dash.to() && !onGround()) {
            // In the air nothing would slow it down, and it would sail past everybody.
            setDeltaMovement(0, getDeltaMovement().y, 0);
        }
        marks.tick(getBukkitLivingEntity(), current, frame, getBukkitEntity().getLocation(), facing(), size());
        onMove(current, frame);
        if (move != current) return;
        for (Strike strike : current.strikes()) {
            if (frame == strike.tick() - SWING_AHEAD && form.swing() != null) sound(form.swing(), 1.4f, 1);
            if (frame == strike.tick()) strike(current, strike, fighters);
        }
        // A blow can begin another scene or change the body.
        if (move != current) return;
        if (frame == current.chainFrom() && hasPrey) {
            String next = nextInChain(current, distance(prey));
            if (next != null) {
                begin(next, 3);
                return;
            }
        }
        if (frame >= current.ticks()) {
            endMove();
            pause = (int) Math.round(form.pause() * pauseFactor);
        }
    }

    private void trample(BossMove current, int frame, List<Player> fighters) {
        Strike next = current.strikes().stream().filter(strike -> strike.tick() > frame).findFirst().orElse(null);
        if (next == null) return;
        Strike body = Strike.line(frame, SHOULDER, next.size());
        double share = damageOf(current.animation()) * next.part();
        for (Player player : fighters) {
            if (!trampled.contains(player.getUniqueId()) && reaches(body, player) && trampled.add(player.getUniqueId()) && hurt(player, current.animation(), share, next.push())) onHit(current, player);
        }
    }

    private boolean reaches(Strike strike, Player player) {
        Location place = player.getLocation();
        if (Math.abs(place.getY() - getY()) > REACH_UP) return false;
        Vector facing = facing(), way = place.toVector().subtract(getBukkitEntity().getLocation().toVector()).setY(0).multiply(1 / size());
        return strike.hits(way.dot(facing), way.getX() * facing.getZ() - way.getZ() * facing.getX());
    }

    private void strike(BossMove current, Strike strike, List<Player> fighters) {
        Location impact = getBukkitEntity().getLocation();
        if (strike.shape() == Strike.Shape.CIRCLE && strike.ahead() > 0) {
            impact.add(facing().multiply(strike.ahead() * size()));
            Telegraph.circle(impact, strike.reach() * size()).by(getBukkitLivingEntity()).onlyFor(this::showsMarksTo).style(TelegraphStyle.QUAKE).strike(8).show();
        }
        onStrike(current, strike, impact);
        if (strike.part() <= 0) return;
        double share = damageOf(current.animation()) * strike.part();
        for (Player player : fighters) {
            if (!trampled.contains(player.getUniqueId()) && reaches(strike, player) && hurt(player, current.animation(), share, strike.push())) onHit(current, player);
        }
        trampled.clear();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        if (scene > 0 && stopShare == 0) return false;
        float before = getHealth();
        boolean hurt;
        hurting = true;
        try {
            hurt = super.hurtServer(level, source, amount, type);
        } finally {
            hurting = false;
        }
        double lost = before - getHealth();
        if (lost > 0 && !isDeadOrDying()) {
            sinceHit = 0;
            boolean open = move != null && move.isOpenAt(moveTick);
            if (stopShare > 0) {
                double part = lost / (getMaxHealth() * stopShare);
                chronicle.damaged(part);
                stop(part);
            } else damageBreakbar(100 * lost / (getMaxHealth() * postureShare) * (open ? OPENING_FACTOR : 1));
        }
        return hurt;
    }

    /**
     * Something that belongs to its body has been hurt, and it feels that. It wears down neither its posture nor its scene.
     *
     * @param damage after what armor has taken off
     */
    protected final void suffer(@NotNull DamageSource source, double damage) {
        if (damage <= 0 || isDeadOrDying()) return;
        hurting = true;
        try {
            setHealth((float) (getHealth() - damage));
        } finally {
            hurting = false;
        }
        if (getHealth() <= 0) die(source);
    }

    /** One great blow must not skip a part of the fight. This comes after armor, or the last bit of a part could never be taken. */
    @Override
    public void setHealth(float health) {
        if (hurting && health < getHealth()) health = (float) (getHealth() - (getHealth() - health) / vitality());
        if (hurting && getCurrentPhase() < phaseThresholds.length) {
            health = Math.max(health, (float) (phaseThresholds[getCurrentPhase()] * getMaxHealth() * JUST_BELOW));
        }
        super.setHealth(health);
    }

    /**
     * Divides what it loses, for a boss that is harder to hurt in a part of its fight. How long the whole fight takes belongs
     * into its health.
     */
    protected double vitality() {
        return 1;
    }

    /** It would show how much is left of all parts of the fight together. */
    @Override
    protected boolean hasNameplate() {
        return false;
    }

    @Override
    protected void onBreakbarBroken() {
        chronicle.kneels();
        endMove();
        pause = PAUSE_AFTER_STAGGER;
        breakbarBrokenDuration = form.staggerTicks();
        restartBrokenTime();
        getNavigation().stop();
        getModel().getAnimationComponent().playAnimation("stagger", false, 2);
    }

    @Override
    protected void onBreakbarRecovered() {
        steady = steadyTicks;
        posture.broken();
    }

    @Override
    public void damageBreakbar(double amount) {
        if (steady == 0) super.damageBreakbar(amount / posture.resistance());
    }

    /** The bar is gone while it cannot be broken. */
    @Override
    public double breakbarShare() {
        if (stopShare > 0) return Math.clamp(1 - stopped, 0, 1);
        return steady > 0 ? BossHealthBar.NOTHING_TO_BREAK : super.breakbarShare();
    }

    private List<Player> fighters() {
        List<Player> result = new ArrayList<>();
        if (hostedPlayers != null) {
            for (Player player : hostedPlayers.get()) if (player.isValid() && player.getWorld() == getBukkitEntity().getWorld()) result.add(player);
            return result;
        }
        for (Player player : nearHome()) {
            if (!player.isOnline() || player.getWorld() != home.getWorld()) continue;
            if (player.isDead() || player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) continue;
            if (player.getLocation().distanceSquared(home) <= sight * sight && QxlInstanceScope.canInteract(this, (org.bukkit.entity.Entity) player)) result.add(player);
        }
        return result;
    }

    /** Everybody who could be in its sight. Nobody gets through the margin before it looks again. */
    private List<Player> nearHome() {
        if (tickCount < lookAgainAt) return nearHome;
        lookAgainAt = tickCount + LOOK_TICKS;
        double reach = sight + LOOK_MARGIN;
        List<Player> near = new ArrayList<>();
        for (Player player : home.getWorld().getPlayers()) {
            if (player.getLocation().distanceSquared(home) <= reach * reach) near.add(player);
        }
        return nearHome = near;
    }

    private void startAgain() {
        chronicle.end("RESET");
        echoes.clear();
        omen.hide();
        closeThreads();
        posture.reset();
        endMove();
        endScene();
        steady = 0;
        prey = null;
        errand = null;
        rested.clear();
        resetFight();
        setHealth(getMaxHealth());
        getNavigation().stop();
        getBukkitEntity().teleport(home);
        if (form != firstForm) changeForm(firstForm);
        onReset();
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (isDeadOrDying()) end();
    }

    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        super.onRemoval(reason);
        end();
    }

    private void end() {
        chronicle.end(isDeadOrDying() ? "DEFEATED" : "REMOVED");
        marks.clear();
        reflection.close();
        echoes.clear();
        omen.close();
        closeThreads();
        effects.close();
    }

    private void closeThreads() {
        tether.close();
        lashes.forEach(Tether::close);
        lashes.clear();
    }

    private void turnTo(Player player, float most) {
        turnTo(player.getX(), player.getZ(), most);
    }

    private void turnTo(double x, double z, float most) {
        float wanted = (float) Math.toDegrees(Math.atan2(getX() - x, z - getZ()));
        float yaw = Mth.approachDegrees(getYRot(), wanted, most);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }
}
