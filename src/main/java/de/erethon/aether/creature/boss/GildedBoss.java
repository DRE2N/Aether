package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.BlowWarnings;
import de.erethon.aether.combat.GildedSettings;
import de.erethon.aether.creature.NPCData;
import de.erethon.hecate.ui.BossHealthBar;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.papyrus.PDamageType;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static de.erethon.aether.creature.boss.GildedMoves.*;

/**
 * The Gilded, a statue that pilgrims have filled with gold until it woke up. At first it only has its sword. Then the
 * gold strikes after the blade and it knows spells. At last it hovers and is out of reach until the crystals that carry
 * its spells are destroyed. Then it falls, and leads its huge hands from the ground until it rises again, see
 * {@link GildedHands}. Sword and hands are read from their movements, magic is always marked on the ground: whoever stands
 * in the colour of danger has to leave, blue calls them, and a skull on the ground kills.
 */
public class GildedBoss extends ActionBoss {

    private static final Key JUDGEMENT = Key.key("aether", "gilded_judgement");
    private static final Key FALL_SOUND = Key.key("item.mace.smash_ground_heavy");
    private static final Key BELL = Key.key("block.bell.use");
    private static final Key TOLL = Key.key("block.bell.resonate");
    private static final Key CAST_SOUND = Key.key("entity.evoker.prepare_summon");
    private static final Key SPEAR_SOUND = Key.key("item.trident.thunder");
    private static final Key GOLD_SOUND = Key.key("entity.blaze.shoot");
    private static final Key CRYSTAL_SOUND = Key.key("block.amethyst_block.chime");
    private static final Key SHATTER_SOUND = Key.key("block.glass.break");
    private static final Key AWAKE_SOUND = Key.key("block.beacon.activate");

    private static final double VITALITY = 3.007;
    private static final int SECOND = 1;
    private static final int THIRD = 2;
    private static final double FIRST_ENDS = 0.7413;
    private static final double SECOND_ENDS = 0.2815;
    /** Shorter than the animation, or he would stand up again before his body changes. */
    private static final int DEATH_TICKS = 97;
    private static final int RISE_TICKS = 84;

    private static final double PILLARS = 13;
    private static final int PILLARS_GROW = 45;
    private static final int COMBO_AFTER = 5;

    /** The gold that follows the blade. */
    private static final double RING_INNER = 5;
    private static final double RING_OUTER = 11;
    private static final int RING_TICKS = 25;
    private static final double RING_DAMAGE = 0.35;
    private static final int CRACK_TICKS = 20;
    private static final double CRACK_ANGLE = Math.PI / 6;
    private static final double CRACK_START = 4.5;
    private static final double CRACK_LENGTH = 20;
    private static final double CRACK_WIDTH = 2.5;
    private static final double CRACK_DAMAGE = 0.4;
    private static final double DASH_DAMAGE = 0.3;
    private static final double DASH_WIDTH = 2.2;
    private static final int TRAIL_TICKS = 60;
    private static final double BURN_DAMAGE = 0.05;

    private static final int SPELL_TICKS = 200;
    private static final int CAST_FRAME = 16;
    /** From the beginning of one rite to the next. */
    private static final int RITE_PERIOD = 760;
    private static final int RITE_WALK = 80;
    private static final int JUDGEMENT_TICKS = 80;
    private static final int JUDGEMENT_SCENE = 100;
    private static final double JUDGEMENT_DAMAGE = 0.95;
    private static final int CONSECRATION_TICKS = 160;
    private static final int CONSECRATION_SCENE = 180;
    /** The share of his health that stops it, which takes a group about half of the time. */
    private static final double CONSECRATION_SHARE = 0.0212 / VITALITY;
    /** It draws the players towards him, so it is only marked around him. */
    private static final double CONSECRATION_RADIUS = 7;
    private static final double CONSECRATION_DAMAGE = 0.6;
    private static final int CONSECRATION_SPEARS = 50;
    private static final int TIDE_TICKS = 40;
    private static final int TIDE_GAP = 24;
    private static final int TIDE_SCENE = 200;
    private static final double TIDE_DAMAGE = 0.35;
    private static final int SPEARS = 3;
    private static final int SPEAR_TICKS = 24;
    /** Ticks of the small powers before the first volley. */
    private static final int SPEARS_AFTER = 5;
    private static final double SPEAR_RADIUS = 2.5;
    private static final double SPEAR_DAMAGE = 0.3;
    private static final int SEAL_TICKS = 100;
    private static final double SEAL_RADIUS = 6;
    private static final double SEAL_DAMAGE = 0.35;
    private static final double SEAL_OWN_DAMAGE = 0.15;
    private static final double SEAL_BURN_RADIUS = 4.5;
    private static final int SEAL_BURN_TICKS = 400;
    private static final double BURDEN_RADIUS = 3.5;
    /** At least that many, even if fewer players fight. */
    private static final int BURDENS = 5;
    /** More than anybody has, because a skull has to mean death. */
    private static final double BURDEN_DAMAGE = 2;

    private static final double CRYSTAL_RADIUS = 17;
    /** The places lie beside the first rays of the cross. */
    private static final double CRYSTAL_ANGLE = Math.toRadians(7.5);
    /** What one crystal can take, as a share of his health without the vitality. */
    private static final double CRYSTAL_HEALTH = 0.04;
    private static final double SHARD_RADIUS = 5;
    private static final int SHARD_TICKS = 30;
    private static final double SHARD_DAMAGE = 0.25;
    /** What it takes to break him, as a share of his health without the vitality. */
    private static final double POSTURE = 0.27;
    private static final double SHOCK_RADIUS = 8;
    private static final int SHOCK_TICKS = 30;
    private static final double SHOCK_DAMAGE = 0.2;
    private static final double CROSS_WIDTH = 4;
    private static final int CROSS_TICKS = 40;
    private static final double CROSS_STEP = Math.PI / 8;
    private static final double CROSS_DAMAGE = 0.45;
    private static final int SCALES_TICKS = 60;
    private static final double SCALES_DAMAGE = 0.45;
    private static final int SUNSET_TICKS = 60;
    /** Ticks that both hammers of a round take, so that both hands are back when the sun sets. */
    private static final int HAMMER_ROOM = 90;
    private static final double SUNSET_DAMAGE = 0.8;
    private static final double FALL_RADIUS = 5;
    private static final int FALL_TICKS = 30;
    /** Ticks of the animation until he hits the ground. */
    private static final int FALLING = 17;
    private static final double FALL_DAMAGE = 0.4;

    /** How long he fights on the ground before he rises again, and what is left of the damage he takes there. */
    private static final int GROUND_TICKS = 500;
    private static final double GROUND_DAMAGE = 0.7;
    private static final int GROUND_PAUSE = 20;
    private static final int GROUND_WALK = 80;
    private static final int LIFT_TICKS = 30;
    private static final int GRIP_TICKS = 80;
    /** The share of his health that opens his hand, which takes a group about half of the time. */
    private static final double GRIP_SHARE = 0.0074 / VITALITY;
    private static final double GRIP_DAMAGE = 0.6;
    private static final double GRIP_ROOM = 0.8;
    private static final NamespacedKey GRIP = new NamespacedKey("aether", "gilded_grip");
    /** How long he lies there after both threads have snapped, and when he hits the ground. */
    private static final int COLLAPSE_TICKS = 120;
    private static final int COLLAPSE_LANDS = 15;
    /** How far a crystal reaches from its middle. */
    private static final double CRYSTAL_SIZE = 0.5;
    /** Where the threads begin, in blocks above the ground. */
    private static final double WRIST_HOVERING = 5;
    private static final double WRIST_STANDING = 2.4;
    private static final double WRIST_LYING = 0.8;

    private record Later(int at, Runnable what) {
    }

    private final GildedSettings settings;
    private final Blasts blasts = new Blasts();
    private final GildedHands hands;
    private final List<Later> plans = new ArrayList<>();
    private final Map<Power, GildedCrystal> crystals = new EnumMap<>(Power.class);
    private final List<Telegraph> shadows = new ArrayList<>();
    /** Whoever carries a seal, and the ticks until it breaks. */
    private final Map<Player, Integer> carriers = new HashMap<>();
    private final Map<UUID, DodgeCue> cues = new HashMap<>();
    /** Whoever this dash has already hit. */
    private final Set<UUID> passed = new HashSet<>();
    private @Nullable Pillars pillars;
    /** Everybody who can fight right now. */
    private List<Player> players = List.of();
    /** Ticks until he gets his next body, or 0. */
    private int changing;
    private int attacks;
    private int nextSpell;
    private int spells;
    private int nextRite;
    private int rites;
    private boolean walking;
    private @Nullable Rite rite;
    /** Ticks until the rite is complete. */
    private int riteLeft;
    /** Ticks until the skulls on the ground kill. */
    private int burden;
    private @Nullable Location trail;
    private int round;
    /** Ticks of this round, or below 0 before the crystals are there. */
    private int beat = -1;
    private int turn;
    /** Ticks since he began with one of the great powers, and how many of them there were. */
    private int step;
    private int acts;
    /** The great power whose turn it is. Its time passes even if its crystal is gone. */
    private @Nullable Power acting;
    private int crossed;
    private int tides;
    private int lying;
    private boolean grounded;
    /** Ticks until he wants to rise again. */
    private int groundLeft;
    /** Whether both threads have snapped and he lies there for the second time. */
    private boolean collapsed;
    /** Ticks since a hand has hunted somebody in the air. */
    private int sinceHammer;
    /** Whoever is in his hand, and where that is. */
    private @Nullable Player held;
    private @Nullable Location grip;
    private int gripLeft;
    /** From 0 to 1, where the hand opens. */
    private double gripWorn;

    protected GildedBoss(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        settings = GildedSettings.of(null);
        hands = new GildedHands(this, BlowWarnings.NONE);
    }

    public GildedBoss(NPCData data, World world) {
        this(data, world, null);
    }

    public GildedBoss(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, STATUE);
        settings = GildedSettings.of(data.getCfg());
        hands = new GildedHands(this, BlowWarnings.of(data.getCfg()));
        phaseThresholds = new double[]{FIRST_ENDS, SECOND_ENDS};
        postureShare = POSTURE / VITALITY;
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        pillars = new Pillars(home(), PILLARS);
    }

    /** Each part of the fight has a bar of its own, although the parts are not equally long. */
    @Override
    protected double vitality() {
        return grounded && !collapsed ? VITALITY / GROUND_DAMAGE : VITALITY;
    }

    @Override
    public double barShare() {
        double health = getHealth() / getMaxHealth();
        return Math.clamp(switch (getCurrentPhase()) {
            case 0 -> (health - FIRST_ENDS) / (1 - FIRST_ENDS);
            case SECOND -> changing > 0 ? 0 : (health - SECOND_ENDS) / (FIRST_ENDS - SECOND_ENDS);
            default -> changing > 0 ? 0 : health / SECOND_ENDS;
        }, 0, 1);
    }

    /** At last only the crystals can bring him down. While he holds somebody, the bar shows how far his hand is open. */
    @Override
    public double breakbarShare() {
        if (held != null) return Math.clamp(1 - gripWorn, 0, 1);
        return getCurrentPhase() == THIRD && !isBreakbarBroken() ? BossHealthBar.NOTHING_TO_BREAK : super.breakbarShare();
    }

    @Override
    public void damageBreakbar(double amount) {
        if (canBeBroken()) super.damageBreakbar(amount);
    }

    @Override
    protected boolean canBeBroken() {
        return getCurrentPhase() != THIRD;
    }

    @Override
    public boolean owns(@NotNull org.bukkit.entity.Entity entity) {
        return hands.owns(entity) || crystals.values().stream().anyMatch(crystal -> crystal.getUUID().equals(entity.getUniqueId()));
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        players = fighters;
        pillars.tick(fighters);
        blasts.tick(fighters);
        for (Later plan : List.copyOf(plans)) {
            if (plan.at > tickCount || !plans.remove(plan)) continue;
            plan.what.run();
        }
        if (burden > 0) burden--;
        carriers.replaceAll((carrier, left) -> left - 1);
        carriers.entrySet().removeIf(entry -> entry.getValue() <= 0 || !fighters.contains(entry.getKey()));
        cues.entrySet().removeIf(entry -> {
            boolean over = entry.getValue().tick();
            if (over) entry.getValue().close();
            return over;
        });
        // After the others, because a new one already counts this tick.
        carriers.forEach(this::cue);
        if (changing > 0) {
            if (--changing == 0) change();
            return;
        }
        if (getCurrentPhase() == SECOND) tickSpells(fighters);
        else if (getCurrentPhase() == THIRD) tickSun(fighters);
        if (getCurrentPhase() == THIRD) hands.tick(grounded && !collapsed && !walking, lying > 0 ? WRIST_LYING : grounded ? WRIST_STANDING : WRIST_HOVERING);
        showOmen();
    }

    /** Tells a player when to roll, if a blow that nobody can walk away from is that close. */
    private void cue(Player player, int left) {
        if (left <= DodgeCue.TICKS && left > 0) cues.computeIfAbsent(player.getUniqueId(), id -> new DodgeCue(getBukkitLivingEntity(), player, left));
    }

    void later(int ticks, Runnable what) {
        plans.add(new Later(tickCount + ticks, what));
    }

    // -- Sword

    @Override
    protected @Nullable String nextMove(double distance) {
        if (getCurrentPhase() == THIRD) return grounded ? hands.next() : null;
        if (getCurrentPhase() == SECOND && nextSpell <= 0 && !walking) return "cast";
        return attacks >= COMBO_AFTER && distance <= form().move("four").far() && isRested("four") ? "four" : null;
    }

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        if (frame == 0) {
            attacks = move.animation().equals("four") ? 0 : move.strikes().isEmpty() ? attacks : attacks + 1;
            passed.clear();
            if (move.animation().equals("four")) sound(BELL, 2.5f, 0.6f);
        }
        if (move.animation().equals("cast") && frame == CAST_FRAME) cast();
        if (getCurrentPhase() == THIRD && frame == 0) hands.launch(move.animation());
        if (move.animation().equals("turn")) charge(move.dash(), frame);
    }

    /** He takes along whoever stands in his way, and in the second part his way burns. */
    private void charge(BossMove.Dash dash, int frame) {
        Location here = getBukkitEntity().getLocation();
        if (frame == dash.from()) {
            trail = here;
            sound(GOLD_SOUND, 1.6f, 0.6f);
        }
        if (frame >= dash.from() && frame <= dash.to()) {
            for (Player player : players) {
                Location place = player.getLocation();
                if (Math.hypot(place.getX() - here.getX(), place.getZ() - here.getZ()) > DASH_WIDTH || Math.abs(place.getY() - here.getY()) > 3) continue;
                if (passed.add(player.getUniqueId())) hurt(player, DASH_DAMAGE, 0.8);
            }
        }
        if (frame != dash.to() + 2 || trail == null) return;
        Vector way = here.toVector().subtract(trail.toVector()).setY(0);
        if (getCurrentPhase() == SECOND && way.length() > 1) burn(Blasts.Area.lane(trail, way, way.length(), 3), TRAIL_TICKS);
        trail = null;
    }

    /** The gold strikes where the blade was not: the sword sends everybody away, and the gold sends them back. */
    @Override
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
        boolean last = strike == move.strikes().getLast();
        if (move.animation().equals("cleave") || move.animation().equals("stomp") || move.animation().equals("four") && last) {
            sound(FALL_SOUND, 2, 0.8f);
            Location edge = strike.shape() == Strike.Shape.LINE ? impact.clone().add(facing().multiply(4 * size())) : impact;
            edge.getWorld().spawnParticle(org.bukkit.Particle.BLOCK, edge, 50, 1, 0.1, 1, edge.clone().subtract(0, 0.5, 0).getBlock().getBlockData());
        }
        if (getCurrentPhase() != SECOND) return;
        switch (move.animation()) {
            case "wide", "stomp" -> ring(impact);
            case "cleave" -> cracks(impact);
            case "four" -> {
                if (last) cracks(impact);
                else if (strike.shape() == Strike.Shape.CIRCLE) ring(impact);
            }
            default -> { }
        }
    }

    private void ring(Location middle) {
        strike(Blasts.Area.ring(middle, RING_INNER, RING_OUTER), RING_TICKS, TelegraphVolume.FLAMES, RING_DAMAGE, GOLD_SOUND);
    }

    private void cracks(Location middle) {
        for (int side = -1; side <= 1; side += 2) {
            Vector way = facing().rotateAroundY(side * CRACK_ANGLE);
            strike(Blasts.Area.lane(middle.clone().add(way.clone().multiply(CRACK_START)), way, CRACK_LENGTH - CRACK_START, CRACK_WIDTH), CRACK_TICKS, TelegraphVolume.FLAMES, CRACK_DAMAGE, GOLD_SOUND);
        }
    }

    void strike(Blasts.Area area, int ticks, TelegraphVolume light, double damage, Key sound) {
        blasts.strike(getBukkitLivingEntity(), area, ticks, light, hit -> {
            soundAt(area.place(), sound, 1.4f, 0.8f);
            hit.forEach(player -> hurt(player, damage, 0.3, PDamageType.MAGIC));
        });
    }

    private static void soundAt(Location place, Key sound, float volume, float pitch) {
        place.getWorld().playSound(net.kyori.adventure.sound.Sound.sound(sound, net.kyori.adventure.sound.Sound.Source.HOSTILE, volume, pitch),
                place.getX(), place.getY() + 1, place.getZ());
    }

    private void burn(Blasts.Area area, int ticks) {
        blasts.burn(getBukkitLivingEntity(), area, ticks, hit -> hit.forEach(player -> hurt(player, BURN_DAMAGE, 0, PDamageType.MAGIC)));
    }

    // -- Spells

    private void tickSpells(List<Player> fighters) {
        if (rite != null) {
            if (--riteLeft == 0) complete(fighters);
            else if (rite == Rite.CONSECRATION) fighters.forEach(player -> cue(player, riteLeft));
            return;
        }
        if (isBreakbarBroken()) return;
        nextSpell--;
        if (--nextRite > 0 || walking || isAttacking() || isInScene()) return;
        walking = true;
        walkTo(home(), RITE_WALK, this::beginRite);
    }

    /** Always in the same order, so that everybody can learn it. */
    private void cast() {
        sound(CAST_SOUND, 2, 0.7f);
        nextSpell = SPELL_TICKS;
        switch (spells++ % 4) {
            case 1 -> seals();
            case 3 -> burden();
            default -> spears(SPEARS);
        }
    }

    private void spears(int volleys) {
        for (int i = 0; i < volleys; i++) {
            later(i * SPEAR_TICKS, () -> {
                for (Player player : players) strike(Blasts.Area.circle(player.getLocation(), SPEAR_RADIUS), SPEAR_TICKS, TelegraphVolume.SPEARS, SPEAR_DAMAGE, SPEAR_SOUND);
            });
        }
    }

    private void seals() {
        List<Player> chosen = new ArrayList<>(players);
        Collections.shuffle(chosen);
        for (Player carrier : chosen.subList(0, Math.min(chosen.size(), chosen.size() > 2 ? 2 : 1))) {
            carriers.put(carrier, SEAL_TICKS);
            carrier.playSound(net.kyori.adventure.sound.Sound.sound(TOLL, net.kyori.adventure.sound.Sound.Source.HOSTILE, 1, 1.4f));
            blasts.carry(getBukkitLivingEntity(), carrier, SEAL_RADIUS, SEAL_TICKS, TelegraphVolume.PILLAR, (place, hit) -> {
                sound(GOLD_SOUND, 2, 0.5f);
                hit.forEach(player -> hurt(player, player == carrier ? SEAL_OWN_DAMAGE : SEAL_DAMAGE, 0.3, PDamageType.MAGIC));
                burn(Blasts.Area.circle(place, SEAL_BURN_RADIUS), SEAL_BURN_TICKS);
            });
        }
    }

    /** Skulls that kill whoever stands on them, below the players and elsewhere in the hall. */
    private void burden() {
        burden = settings.skullTicks();
        List<Location> places = Blasts.apart(players.stream().map(Player::getLocation).toList(), home(), HALL - 2 * BURDEN_RADIUS, BURDEN_RADIUS, BURDENS, ThreadLocalRandom.current());
        for (Location place : places) {
            blasts.kill(getBukkitLivingEntity(), place, BURDEN_RADIUS, settings.skullTicks(), TelegraphVolume.PILLAR, hit -> hit.forEach(player -> hurt(player, BURDEN_DAMAGE, 0, PDamageType.PURE)));
        }
        later(settings.skullTicks(), () -> sound(FALL_SOUND, 2.5f, 0.6f));
    }

    /** Always in the same order. Each of them wants something else: cover, strength or the right step. */
    private void beginRite() {
        begin(Rite.values()[rites++ % Rite.values().length]);
    }

    private void begin(Rite next) {
        walking = false;
        nextRite = RITE_PERIOD;
        nextSpell = Math.max(nextSpell, SPELL_TICKS);
        // Nothing else is on the ground now, or nobody could do what the rite asks for.
        stopMagic();
        rite = next;
        riteLeft = ticks(rite);
        switch (rite) {
            case JUDGEMENT -> beginJudgement();
            case CONSECRATION -> beginConsecration();
            case TIDE -> {
                playScene("tide", TIDE_SCENE, 5);
                sound(BELL, 3, 0.5f);
                tide(TIDE_BOTH_WAYS);
            }
        }
    }

    private static int ticks(Rite rite) {
        return switch (rite) {
            case JUDGEMENT -> JUDGEMENT_TICKS;
            case CONSECRATION -> CONSECRATION_TICKS;
            case TIDE -> TIDE_TICKS + (TIDE_BOTH_WAYS.size() - 1) * TIDE_GAP;
        };
    }

    private void complete(List<Player> fighters) {
        Rite done = rite;
        rite = null;
        if (done == Rite.JUDGEMENT) judge(fighters);
        if (done != Rite.CONSECRATION) return;
        cannotBeStopped();
        sound(SPEAR_SOUND, 4, 0.6f);
        fighters.forEach(player -> hurt(player, CONSECRATION_DAMAGE, 0.6, PDamageType.MAGIC));
    }

    private void beginJudgement() {
        playScene("judgement", JUDGEMENT_SCENE, 5);
        effects.show(JUDGEMENT);
        sound(TOLL, 4, 0.5f);
        shadows.add(Telegraph.circle(home(), HALL).by(getBukkitLivingEntity()).style(TelegraphStyle.PYRE).timer().charge(JUDGEMENT_TICKS).show());
        for (Location pillar : pillars.standing()) {
            Vector way = pillar.toVector().subtract(home().toVector()).setY(0);
            double far = way.length();
            shadows.add(Telegraph.lane(pillar.clone().add(way.clone().normalize().multiply(2)), way, HALL - far - 2, 2 * Pillars.HALF_SHADOW + 1)
                    .by(getBukkitLivingEntity()).aura().style(TelegraphStyle.BULWARK).charge(JUDGEMENT_TICKS).show());
        }
    }

    /** He kneels and draws the gold out of the ground. No pillar helps, only striking him down. */
    private void beginConsecration() {
        playStoppableScene("consecrate", CONSECRATION_SCENE, 5, CONSECRATION_SHARE);
        sound(CAST_SOUND, 3, 0.5f);
        shadows.add(Telegraph.circle(home(), CONSECRATION_RADIUS).by(getBukkitLivingEntity()).aura().style(TelegraphStyle.BULWARK).gather().timer().charge(CONSECRATION_TICKS).show());
        for (int at = CONSECRATION_SPEARS / 2; at + SPEAR_TICKS < CONSECRATION_TICKS; at += CONSECRATION_SPEARS) later(at, () -> spears(1));
    }

    @Override
    protected void onStopped() {
        stopMagic();
        sound(SHATTER_SOUND, 3, 0.6f);
    }

    /**
     * Rings that follow each other through the whole hall. Whoever steps over the line behind the last one is safe.
     *
     * @param rings which of them come one after the other, counted from the middle
     */
    private void tide(List<Integer> rings) {
        for (int i = 0; i < rings.size(); i++) {
            Blasts.Area area = tideRing(home(), rings.get(i));
            later(i * TIDE_GAP, () -> strike(area, TIDE_TICKS, TelegraphVolume.WAVE, TIDE_DAMAGE, GOLD_SOUND));
        }
    }

    private void judge(List<Player> fighters) {
        List<Player> hidden = pillars.hide(fighters);
        sound(SPEAR_SOUND, 4, 0.6f);
        effects.hide(JUDGEMENT);
        for (Player player : fighters) if (!hidden.contains(player)) hurt(player, JUDGEMENT_DAMAGE, 0.6, PDamageType.MAGIC);
    }

    // -- The hovering sun

    private void tickSun(List<Player> fighters) {
        if (lying > 0) {
            lying--;
            return;
        }
        if (grounded) {
            if (!collapsed) tickGround();
            return;
        }
        // Without it he would stand on the ground between two gestures.
        if (!getModel().getAnimationComponent().isBusy()) getModel().getAnimationComponent().playAnimation("hover", true, 4);
        // Nothing pushes him out of the middle.
        Location home = home();
        setPos(home.getX(), getY(), home.getZ());
        if (beat < 0) return;
        for (Map.Entry<Power, GildedCrystal> entry : List.copyOf(crystals.entrySet())) {
            GildedCrystal crystal = entry.getValue();
            if (crystal.isAlive() && !crystal.isRemoved()) continue;
            crystals.remove(entry.getKey());
            sound(SHATTER_SOUND, 3, 0.6f);
            // Its last light drives away whoever has just destroyed it.
            if (!crystals.isEmpty()) strike(Blasts.Area.circle(crystal.getBukkitEntity().getLocation(), SHARD_RADIUS), SHARD_TICKS, TelegraphVolume.WAVE, SHARD_DAMAGE, GOLD_SOUND);
        }
        if (crystals.isEmpty()) {
            fall();
            return;
        }
        Round now = Round.of(round);
        int left = now.ticks() - beat;
        if (left == SUNSET_TICKS) {
            sign("sunset");
            shadows.add(Telegraph.circle(home(), HALL).by(getBukkitLivingEntity()).style(TelegraphStyle.PYRE).timer().charge(SUNSET_TICKS).show());
            effects.show(JUDGEMENT);
            sound(TOLL, 4, 0.5f);
        }
        if (left <= 0) {
            sunset(fighters);
            return;
        }
        if (left > SUNSET_TICKS) act(left - SUNSET_TICKS);
        else fighters.forEach(player -> cue(player, left));
        beat++;
    }

    /**
     * The great powers go through the whole hall, so they take turns. In the pause between them the others have their time.
     * With every crystal less there is less to look out for.
     *
     * @param left ticks until the sun begins to set, for which both hands are needed
     */
    private void act(int left) {
        List<Power> great = crystals.keySet().stream().filter(Power::isGreat).toList();
        List<Power> small = crystals.keySet().stream().filter(power -> !power.isGreat()).toList();
        int pause = great.isEmpty() ? 0 : GREAT_TICKS;
        if (step >= turnTicks(!great.isEmpty(), !small.isEmpty())) {
            step = 0;
            acts++;
        }
        if (step == 0) acting = great.isEmpty() ? null : great.get(acts % great.size());
        // Another one must not step in for it, or both would go through the hall at once.
        if (step < pause) {
            if (acting != null && great.contains(acting)) useGreat(acting, step);
        } else small.forEach(power -> useSmall(power, step - pause, left, small.size() > 1));
        // After the seals, because whoever carries one is spared.
        sinceHammer++;
        if (left > HAMMER_ROOM && isHammerTime(step, pause, !small.isEmpty(), sinceHammer) && hands.hammer(round, carriers.keySet())) {
            sinceHammer = 0;
            if (small.isEmpty()) gesture("hammer_l", 4);
        }
        step++;
    }

    /** His hands show the same as he does, so that everybody knows which spell comes. */
    private void sign(String spell) {
        gesture(spell, 4);
        hands.sign(spell);
    }

    private void useGreat(Power power, int step) {
        if (step == 0) sign(power.name().toLowerCase(Locale.ROOT));
        switch (power) {
            case CROSS -> {
                if (step % CROSS_TICKS == 0 && step + CROSS_TICKS <= GREAT_TICKS) cross();
            }
            case TIDE -> {
                if (step == 0) tide(tides++ % 2 == 0 ? TIDE_OUT : TIDE_BACK);
            }
            case SCALES -> {
                if (step == 0) weigh();
            }
            default -> { }
        }
    }

    /**
     * @param left  ticks until the sun begins to set. Whatever takes the players somewhere else has to be over by then
     * @param among whether other small powers come at the same time
     */
    private void useSmall(Power power, int step, int left, boolean among) {
        switch (power) {
            case SPEARS -> {
                // All of them have landed before the next great power begins.
                int since = step - SPEARS_AFTER;
                if (since < 0 || since % SPEAR_TICKS != 0 || since >= SPEARS * SPEAR_TICKS) return;
                // The others show their sign at the same time, and they matter more.
                if (since == 0 && !among) sign("spears");
                spears(1);
            }
            case SEAL -> {
                if (step != 0 || left < SEAL_TICKS) return;
                sign("seal");
                seals();
            }
            case BURDEN -> {
                if (step != 10 || left < settings.skullTicks()) return;
                sign("burden");
                burden();
            }
            default -> { }
        }
    }

    /** One half of the hall and then the other. The line between them lies elsewhere every time. */
    private void weigh() {
        Vector line = new Vector(1, 0, 0).rotateAroundY(ThreadLocalRandom.current().nextDouble(2 * Math.PI));
        strike(half(home(), line), SCALES_TICKS, TelegraphVolume.FLAMES, SCALES_DAMAGE, GOLD_SOUND);
        later(SCALES_TICKS, () -> strike(half(home(), line.clone().multiply(-1)), SCALES_TICKS, TelegraphVolume.FLAMES, SCALES_DAMAGE, GOLD_SOUND));
    }

    /** Four rays out of the middle, a little further around every time. */
    private void cross() {
        double angle = crossed++ * CROSS_STEP;
        for (int i = 0; i < 2; i++) {
            Vector way = new Vector(1, 0, 0).rotateAroundY(-angle - i * Math.PI / 2);
            strike(Blasts.Area.across(home(), way, 2 * HALL, CROSS_WIDTH), CROSS_TICKS, TelegraphVolume.BEAM, CROSS_DAMAGE, GOLD_SOUND);
        }
    }

    private void beginRound() {
        beat = -1;
        crossed = 0;
        step = 0;
        acts = 0;
        sinceHammer = HAMMER_PERIOD;
        standBy();
        strike(Blasts.Area.circle(home(), SHOCK_RADIUS), SHOCK_TICKS, TelegraphVolume.WAVE, SHOCK_DAMAGE, FALL_SOUND);
        later(SHOCK_TICKS, this::placeCrystals);
    }

    private void placeCrystals() {
        List<Power> powers = Round.of(round).powersFor(hostedGroup() > 0 ? hostedGroup() : players.size());
        for (int i = 0; i < powers.size(); i++) {
            double angle = CRYSTAL_ANGLE + crystalPlace(i, powers.size(), turn) * 2 * Math.PI / CRYSTAL_PLACES;
            GildedCrystal crystal = helper(powers.get(i).creature(), GildedCrystal.class, home().add(Math.cos(angle) * CRYSTAL_RADIUS, 0, Math.sin(angle) * CRYSTAL_RADIUS), CRYSTAL_HEALTH);
            if (crystal != null) crystals.put(powers.get(i), crystal);
        }
        turn++;
        beat = 0;
        sound(CRYSTAL_SOUND, 4, 0.7f);
    }

    /** They were too slow, and the round goes on with the crystals that are left. */
    private void sunset(List<Player> fighters) {
        effects.hide(JUDGEMENT);
        sound(SPEAR_SOUND, 4, 0.6f);
        stopMagic();
        fighters.forEach(player -> hurt(player, SUNSET_DAMAGE, 0, PDamageType.MAGIC));
        beat = 0;
        step = 0;
    }

    private void fall() {
        stopMagic();
        beat = -1;
        strike(Blasts.Area.circle(home(), FALL_RADIUS), FALL_TICKS, TelegraphVolume.WAVE, FALL_DAMAGE, FALL_SOUND);
        sound(AWAKE_SOUND, 3, 0.5f);
        later(FALL_TICKS - FALLING, () -> {
            lying = SUN.staggerTicks();
            endScene();
            breakBreakbar();
            hands.stagger();
        });
    }

    @Override
    protected void onBreakbarRecovered() {
        super.onBreakbarRecovered();
        if (getCurrentPhase() != THIRD || changing > 0) return;
        lying = 0;
        if (collapsed) {
            collapsed = false;
            groundLeft = 0;
            return;
        }
        land();
    }

    // -- On the ground

    private void land() {
        grounded = true;
        groundLeft = GROUND_TICKS;
        hands.land();
        holdBack(GROUND_PAUSE);
    }

    private void tickGround() {
        if (held != null) tickGrip();
        if (groundLeft > 0) groundLeft--;
        if (groundLeft > 0 || walking || isAttacking() || isInScene() || !hands.areFree()) return;
        walking = true;
        walkTo(home(), GROUND_WALK, this::lift);
    }

    private void lift() {
        walking = false;
        grounded = false;
        round++;
        playScene("lift", LIFT_TICKS + 1, 4);
        hands.lift();
        sound(AWAKE_SOUND, 3, 0.8f);
        later(LIFT_TICKS, this::beginRound);
    }

    void thud(Location place) {
        soundAt(place, FALL_SOUND, 2, 0.7f);
        place.getWorld().spawnParticle(org.bukkit.Particle.BLOCK, place, 50, 1, 0.1, 1, place.clone().subtract(0, 0.5, 0).getBlock().getBlockData());
    }

    private static double flatDistance(Player player, Location place) {
        return Math.hypot(player.getX() - place.getX(), player.getZ() - place.getZ());
    }

    /** One of his hands has closed around somebody there. */
    void hold(Player player, Location place) {
        held = player;
        grip = place;
        gripLeft = GRIP_TICKS;
        gripWorn = 0;
        for (Attribute attribute : List.of(Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH)) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null) continue;
            instance.removeModifier(GRIP);
            instance.addTransientModifier(new AttributeModifier(GRIP, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
        begin("grip", 2);
        sound(CAST_SOUND, 2, 0.5f);
        keepInHand();
    }

    /**
     * Somebody has struck the hand that holds a player.
     *
     * @param share of his health
     * @param torn  whether its thread has snapped, and then it cannot hold anybody
     */
    void loosen(double share, boolean torn) {
        if (held == null) return;
        gripWorn += share / GRIP_SHARE;
        if (gripWorn >= 1 || torn) release();
    }

    private void release() {
        letGo();
        hands.recoil();
        begin("recoil", 2);
        sound(SHATTER_SOUND, 3, 0.8f);
    }

    /** A stuck hand has been hurt. It is no part of the body that takes less on the ground. */
    void feel(DamageSource source, double damage) {
        suffer(source, damage * vitality() / VITALITY);
    }

    /** The share of his health that this damage to a hand costs him. */
    double shareOf(double damage) {
        return damage / VITALITY / getMaxHealth();
    }

    /** Without both threads there is nothing left that holds him up. */
    void collapse() {
        letGo();
        walking = false;
        collapsed = true;
        lying = COLLAPSE_TICKS;
        endScene();
        breakBreakbar();
        sound(AWAKE_SOUND, 3, 0.5f);
        later(COLLAPSE_LANDS, () -> thud(getBukkitEntity().getLocation()));
    }

    @Override
    protected void onBreakbarBroken() {
        super.onBreakbarBroken();
        if (!collapsed) return;
        breakbarBrokenDuration = COLLAPSE_TICKS;
        restartBrokenTime();
        gesture("collapse", 2);
    }

    void crackCrystals(Location place, double radius, double share) {
        for (GildedCrystal crystal : List.copyOf(crystals.values())) {
            if (crystal.isDeadOrDying() || Math.hypot(crystal.getX() - place.getX(), crystal.getZ() - place.getZ()) > radius + CRYSTAL_SIZE) continue;
            crystal.crack(share);
            soundAt(place, SHATTER_SOUND, 3, 0.9f);
        }
    }

    List<Player> players() {
        return players;
    }

    int round() {
        return round;
    }

    int groundLeft() {
        return groundLeft;
    }

    /** Skills could carry them away, although they cannot walk. */
    private void keepInHand() {
        if (flatDistance(held, grip) <= GRIP_ROOM && Math.abs(held.getY() - grip.getY()) <= GRIP_ROOM) return;
        Location back = grip.clone();
        back.setRotation(held.getYaw(), held.getPitch());
        held.teleport(back);
        held.setVelocity(new Vector());
    }

    private void tickGrip() {
        // After a reconnect the same player is somebody else, and nobody holds them.
        if (!players.contains(held) || !held.isValid()) {
            release();
            return;
        }
        keepInHand();
        if (--gripLeft > 0) return;
        Player crushed = held;
        letGo();
        thud(crushed.getLocation());
        hurt(crushed, GRIP_DAMAGE, 0.9);
    }

    @Override
    protected void onNobodyLeft() {
        hands.calm();
        if (held == null) return;
        letGo();
        holdBack(0);
    }

    private void letGo() {
        if (held == null) return;
        for (Attribute attribute : List.of(Attribute.MOVEMENT_SPEED, Attribute.JUMP_STRENGTH)) {
            AttributeInstance instance = held.getAttribute(attribute);
            if (instance != null) instance.removeModifier(GRIP);
        }
        held = null;
        grip = null;
        gripLeft = 0;
    }

    // -- From one body to the next

    @Override
    protected void onPhaseStart(int phase) {
        super.onPhaseStart(phase);
        stopMagic();
        changing = DEATH_TICKS;
        playScene("death", DEATH_TICKS + RISE_TICKS, 6);
        sound(TOLL, 4, 0.6f);
    }

    private void change() {
        sound(AWAKE_SOUND, 4, 0.6f);
        attacks = 0;
        if (getCurrentPhase() == SECOND) {
            changeForm(RIFT);
            playScene("rise", RISE_TICKS, 0);
            nextSpell = SPELL_TICKS / 2;
            nextRite = RITE_PERIOD * 2 / 3;
            spells = 0;
            rites = 0;
            return;
        }
        pillars.breakAll();
        // The light carries him to the middle at once, as he hovers there anyway.
        Location home = home();
        setPos(home.getX(), home.getY(), home.getZ());
        changeForm(SUN);
        playScene("rise", RISE_TICKS + 1, 0);
        hands.summon();
        hands.rise();
        round = 0;
        later(RISE_TICKS, this::beginRound);
    }

    private void showOmen() {
        for (Player player : players) tellOwn(player);
        if (rite != null) omen.show(Component.translatable("aether.gilded." + rite.name().toLowerCase(Locale.ROOT)), mood(rite), (double) riteLeft / ticks(rite));
        else if (burden > 0) omen.show(Component.translatable("aether.gilded.burden"), OmenBar.Mood.DEADLY, (double) burden / settings.skullTicks());
        else if (held != null) omen.show(Component.translatable("aether.gilded.grip", held.name()), OmenBar.Mood.DANGER, (double) gripLeft / GRIP_TICKS);
        else if (collapsed) omen.show(Component.translatable("aether.gilded.collapsed"), OmenBar.Mood.CHANCE, (double) lying / COLLAPSE_TICKS);
        else if (grounded && hands.stuck() >= 0) omen.show(Component.translatable("aether.gilded.stuck"), OmenBar.Mood.CHANCE, hands.stuck());
        else if (grounded) omen.show(Component.translatable("aether.gilded.grounded"), OmenBar.Mood.CHANCE, (double) groundLeft / GROUND_TICKS);
        else if (lying > 0) omen.show(Component.translatable("aether.gilded.fallen"), OmenBar.Mood.CHANCE, (double) lying / SUN.staggerTicks());
        else if (getCurrentPhase() == THIRD && beat >= 0) {
            int all = Round.of(round).ticks();
            boolean late = all - beat <= SUNSET_TICKS;
            omen.show(late ? Component.translatable("aether.gilded.sunset") : Component.translatable("aether.gilded.crystals", Component.text(crystals.size())),
                    late ? OmenBar.Mood.DANGER : OmenBar.Mood.CHANCE, (double) (all - beat) / all);
        } else omen.hide();
    }

    /** What only this player has to do: roll, carry a seal away, stay clear of one, or stay behind a pillar. */
    private void tellOwn(Player player) {
        Integer seal = carriers.get(player);
        int left = seal != null ? seal : rite == Rite.CONSECRATION ? riteLeft : getCurrentPhase() == THIRD && beat >= 0 ? Round.of(round).ticks() - beat : 0;
        if (cues.containsKey(player.getUniqueId()) && left > 0 && left <= DodgeCue.TICKS) {
            boolean now = DodgeCue.isNow(left);
            omen.tell(player, Component.translatable(now ? "aether.gilded.dodge.now" : "aether.gilded.dodge.soon"), now ? OmenBar.Mood.CHANCE : OmenBar.Mood.DANGER, (double) left / DodgeCue.TICKS);
        } else if (seal != null) omen.tell(player, Component.translatable("aether.gilded.seal.own"), OmenBar.Mood.DANGER, (double) seal / SEAL_TICKS);
        else if (hands.threat(player) instanceof GildedHands.Threat threat) omen.tell(player, Component.translatable(threat.text()), OmenBar.Mood.DANGER, (double) (threat.until() - tickCount) / threat.ticks());
        else if (!carriers.isEmpty()) omen.tell(player, Component.translatable("aether.gilded.seal.other"), OmenBar.Mood.DANGER, (double) Collections.max(carriers.values()) / SEAL_TICKS);
        else if (rite == Rite.JUDGEMENT && pillars.covers(player)) omen.tell(player, Component.translatable("aether.gilded.covered"), OmenBar.Mood.DONE, (double) riteLeft / ticks(rite));
    }

    /** What the players can stop is blue. */
    private static OmenBar.Mood mood(Rite rite) {
        return rite == Rite.CONSECRATION ? OmenBar.Mood.CHANCE : OmenBar.Mood.DANGER;
    }

    /** Everything on the ground fades, without hurting anybody. */
    private void stopMagic() {
        letGo();
        hands.calm();
        blasts.clear();
        plans.clear();
        shadows.forEach(Telegraph::close);
        shadows.clear();
        cues.values().forEach(DodgeCue::close);
        cues.clear();
        carriers.clear();
        effects.hide(JUDGEMENT);
        omen.hide();
        burden = 0;
        rite = null;
        riteLeft = 0;
        walking = false;
        trail = null;
    }

    private void clearCrystals() {
        for (GildedCrystal crystal : crystals.values()) if (!crystal.isRemoved()) crystal.remove(Entity.RemovalReason.DISCARDED);
        crystals.clear();
    }

    @Override
    protected void onReset() {
        stopMagic();
        clearCrystals();
        hands.clear();
        pillars.restore();
        changing = 0;
        attacks = 0;
        spells = 0;
        rites = 0;
        round = 0;
        turn = 0;
        beat = -1;
        lying = 0;
        grounded = false;
        collapsed = false;
        groundLeft = 0;
    }

    /**
     * Knows "ground", "fall" and "hover", or "hover2" and "ground2" for the second round, up to 9. "hammer" sends a hand after
     * somebody while he hovers. "fist", "sweep", "clap", "slam", "grab" and "three" are the attacks of his hands on the
     * ground, "cut" snaps one of their threads and "cut2" both. The rites and spells of his second body are
     * called "judgement", "consecration", "flood", "seal", "burden" and "spears", and "sunset" ends a round.
     */
    @Override
    public boolean rehearse(@NotNull String part) {
        Runnable magic = switch (part) {
            case "judgement" -> () -> begin(Rite.JUDGEMENT);
            case "consecration" -> () -> begin(Rite.CONSECRATION);
            case "flood" -> () -> begin(Rite.TIDE);
            case "seal" -> this::seals;
            case "burden" -> this::burden;
            case "spears" -> () -> spears(SPEARS);
            default -> null;
        };
        if (magic != null) {
            rehearse(magic);
            return true;
        }
        if (part.equals("sunset")) {
            if (getCurrentPhase() != THIRD || beat < 0) return false;
            beat = Round.of(round).ticks() - SUNSET_TICKS;
            return true;
        }
        if (part.equals("hammer")) {
            if (getCurrentPhase() == THIRD && beat >= 0) return hands.hammer(round, carriers.keySet());
            rehearseSun("hover");
            later(SHOCK_TICKS + 1, () -> hands.hammer(round, carriers.keySet()));
            return true;
        }
        if (part.equals("cut") || part.equals("cut2")) {
            bringDown();
            return hands.cutNext() && (part.equals("cut") || hands.cutNext());
        }
        for (Attack attack : Attack.values()) {
            if (!part.equals(attack.name().toLowerCase(Locale.ROOT))) continue;
            bringDown();
            String body = hands.rehearse(attack);
            if (body != null) begin(body, 5);
            return body != null;
        }
        if (part.matches("(hover|ground)[1-9]?|fall")) {
            rehearseSun(part);
            return true;
        }
        return super.rehearse(part);
    }

    private void bringDown() {
        if (getCurrentPhase() != THIRD || !grounded || collapsed || walking) rehearseSun("ground");
    }

    private void rehearseSun(String part) {
        boolean hovers = part.startsWith("hover");
        stopMagic();
        clearCrystals();
        pillars.breakAll();
        changing = 0;
        lying = 0;
        grounded = false;
        collapsed = false;
        beat = -1;
        if (form() != SUN) changeForm(SUN);
        skipToPhase(THIRD);
        standBy();
        hands.summon();
        char number = part.charAt(part.length() - 1);
        if (Character.isDigit(number)) round = number - '1';
        else if (hovers) round = 0;
        if (hovers) {
            beginRound();
            hands.lift();
        } else if (part.equals("fall")) fall();
        else {
            endScene();
            land();
        }
    }

    private void rehearse(Runnable magic) {
        stopMagic();
        clearCrystals();
        hands.clear();
        changing = 0;
        lying = 0;
        grounded = false;
        collapsed = false;
        beat = -1;
        // The pillars broke before he hovered, and need a moment to grow again.
        boolean hovered = form() == SUN;
        if (hovered) pillars.restore();
        if (form() != RIFT) changeForm(RIFT);
        skipToPhase(SECOND);
        standBy();
        endScene();
        nextRite = RITE_PERIOD;
        nextSpell = SPELL_TICKS;
        Location home = home();
        setPos(home.getX(), home.getY(), home.getZ());
        if (hovered) later(PILLARS_GROW, magic);
        else magic.run();
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (!isDeadOrDying()) return;
        hands.leave();
        end();
    }

    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        super.onRemoval(reason);
        end();
    }

    private void end() {
        stopMagic();
        clearCrystals();
        hands.clear();
        if (pillars != null) pillars.clear();
    }
}
