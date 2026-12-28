package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.qxl.QxlMobSpawner;
import de.erethon.hecate.ui.BossHealthBar;
import de.erethon.hecate.ui.OmenBar;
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
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static de.erethon.aether.creature.boss.GildedMoves.*;

/**
 * The Gilded, a statue that pilgrims have filled with gold until it woke up. At first it only has its sword. Then the
 * gold strikes after the blade and it knows spells, and at last it hovers and is out of reach until the crystals that
 * carry its spells are destroyed. The sword is read from its body, magic is always marked on the ground.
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

    private static final int SECOND = 1;
    private static final int THIRD = 2;
    private static final double FIRST_ENDS = 0.58;
    private static final double SECOND_ENDS = 0.13;
    /** Shorter than the animation, or he would stand up again before his body changes. */
    private static final int DEATH_TICKS = 97;
    private static final int RISE_TICKS = 84;

    private static final double PILLARS = 13;
    /** How far the hall reaches from its middle. */
    private static final double HALL = 23;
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

    private static final int SPELL_TICKS = 280;
    private static final int CAST_FRAME = 16;
    private static final int JUDGEMENT_PERIOD = 1000;
    private static final int JUDGEMENT_WALK = 80;
    private static final int JUDGEMENT_TICKS = 120;
    private static final int JUDGEMENT_SCENE = 140;
    private static final double JUDGEMENT_DAMAGE = 0.95;
    private static final int SPEARS = 3;
    private static final int SPEAR_TICKS = 24;
    private static final double SPEAR_RADIUS = 2.5;
    private static final double SPEAR_DAMAGE = 0.3;
    private static final int SEAL_TICKS = 100;
    private static final double SEAL_RADIUS = 6;
    private static final double SEAL_DAMAGE = 0.35;
    private static final double SEAL_OWN_DAMAGE = 0.15;
    private static final double SEAL_BURN_RADIUS = 4.5;
    private static final int SEAL_BURN_TICKS = 400;
    private static final int BURDEN_TICKS = 100;
    private static final double BURDEN_RADIUS = 4;
    private static final double BURDEN_PLACE = 7.5;
    private static final double BURDEN_DAMAGE = 0.4;
    private static final double BURDEN_IGNORED = 0.6;

    private static final int CRYSTAL_PLACES = 6;
    private static final double CRYSTAL_RADIUS = 17;
    /** The places lie beside the first rays of the cross. */
    private static final double CRYSTAL_ANGLE = Math.toRadians(7.5);
    /** What one crystal can take, as a share of his health. */
    private static final double CRYSTAL_HEALTH = 0.02;
    private static final double VITALITY = 3;
    private static final double SHOCK_RADIUS = 8;
    private static final int SHOCK_TICKS = 30;
    private static final double SHOCK_DAMAGE = 0.2;
    private static final double CROSS_WIDTH = 4;
    private static final int CROSS_TICKS = 40;
    private static final double CROSS_STEP = Math.PI / 8;
    private static final double CROSS_DAMAGE = 0.45;
    /** Ticks for which spears or cross go on until it is the turn of the other one. */
    private static final int TURN_TICKS = 100;
    private static final int SUNSET_TICKS = 60;
    private static final double SUNSET_DAMAGE = 0.8;
    private static final double FALL_RADIUS = 5;
    private static final int FALL_TICKS = 30;
    /** Ticks of the animation until he hits the ground. */
    private static final int FALLING = 17;
    private static final double FALL_DAMAGE = 0.4;

    private record Later(int at, Runnable what) {
    }

    private final Blasts blasts = new Blasts();
    private final List<Later> plans = new ArrayList<>();
    private final Map<Power, GildedCrystal> crystals = new EnumMap<>(Power.class);
    private final List<Telegraph> shadows = new ArrayList<>();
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
    private int nextJudgement;
    private boolean walking;
    /** Ticks until the judgement, or 0. */
    private int judging;
    /** Ticks until the players have to share the light. */
    private int burden;
    private @Nullable Location trail;
    private int round;
    /** Ticks of this round, or below 0 before the crystals are there. */
    private int beat = -1;
    private int turn;
    private int crossed;
    private int lying;

    protected GildedBoss(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public GildedBoss(NPCData data, World world) {
        this(data, world, null);
    }

    public GildedBoss(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, STATUE);
        phaseThresholds = new double[]{FIRST_ENDS, SECOND_ENDS};
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        pillars = new Pillars(home(), PILLARS);
    }

    /** Each part of the fight has a bar of its own, although the parts are not equally long. */
    @Override
    protected double vitality() {
        return VITALITY;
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

    /** Only the crystals can bring him down while he hovers. */
    @Override
    public double breakbarShare() {
        return getCurrentPhase() == THIRD && !isBreakbarBroken() ? BossHealthBar.NOTHING_TO_BREAK : super.breakbarShare();
    }

    @Override
    public boolean owns(@NotNull org.bukkit.entity.Entity entity) {
        return crystals.values().stream().anyMatch(crystal -> crystal.getUUID().equals(entity.getUniqueId()));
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
        if (changing > 0) {
            if (--changing == 0) change();
            return;
        }
        if (getCurrentPhase() == SECOND) tickSpells(fighters);
        else if (getCurrentPhase() == THIRD) tickSun(fighters);
        showOmen();
    }

    private void later(int ticks, Runnable what) {
        plans.add(new Later(tickCount + ticks, what));
    }

    // -- Sword

    @Override
    protected @Nullable String nextMove(double distance) {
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

    private void strike(Blasts.Area area, int ticks, TelegraphVolume light, double damage, Key sound) {
        blasts.strike(getBukkitLivingEntity(), area, ticks, light, hit -> {
            area.place().getWorld().playSound(net.kyori.adventure.sound.Sound.sound(sound, net.kyori.adventure.sound.Sound.Source.HOSTILE, 1.4f, 0.8f),
                    area.place().getX(), area.place().getY() + 1, area.place().getZ());
            hit.forEach(player -> hurt(player, damage, 0.3));
        });
    }

    private void burn(Blasts.Area area, int ticks) {
        blasts.burn(getBukkitLivingEntity(), area, ticks, hit -> hit.forEach(player -> hurt(player, BURN_DAMAGE, 0)));
    }

    // -- Spells

    private void tickSpells(List<Player> fighters) {
        if (judging > 0) {
            if (--judging == 0) judge(fighters);
            return;
        }
        if (isBreakbarBroken()) return;
        nextSpell--;
        if (--nextJudgement > 0 || walking || isAttacking() || isInScene()) return;
        walking = true;
        walkTo(home(), JUDGEMENT_WALK, this::beginJudgement);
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
            carrier.playSound(net.kyori.adventure.sound.Sound.sound(TOLL, net.kyori.adventure.sound.Sound.Source.HOSTILE, 1, 1.4f));
            blasts.carry(getBukkitLivingEntity(), carrier, SEAL_RADIUS, SEAL_TICKS, TelegraphVolume.PILLAR, (place, hit) -> {
                sound(GOLD_SOUND, 2, 0.5f);
                hit.forEach(player -> hurt(player, player == carrier ? SEAL_OWN_DAMAGE : SEAL_DAMAGE, 0.3));
                burn(Blasts.Area.circle(place, SEAL_BURN_RADIUS), SEAL_BURN_TICKS);
            });
        }
    }

    /** The only light in which they should stand, so it is not drawn as a danger. */
    private void burden() {
        burden = BURDEN_TICKS;
        Vector way = new Vector(1, 0, 0).rotateAroundY(ThreadLocalRandom.current().nextDouble(2 * Math.PI));
        Location place = home().add(way.multiply(BURDEN_PLACE));
        Blasts.Area area = Blasts.Area.circle(place, BURDEN_RADIUS);
        shadows.removeIf(Telegraph::isOver);
        shadows.add(Telegraph.circle(place, BURDEN_RADIUS).by(getBukkitLivingEntity()).aura().style(TelegraphStyle.HOLY).volume(TelegraphVolume.PILLAR).gather().timer().charge(BURDEN_TICKS).show());
        later(BURDEN_TICKS, () -> {
            List<Player> standing = players;
            List<Player> inside = standing.stream().filter(area::hits).toList();
            sound(FALL_SOUND, 2.5f, 0.6f);
            if (inside.isEmpty()) standing.forEach(player -> hurt(player, BURDEN_IGNORED, 0));
            else inside.forEach(player -> hurt(player, BURDEN_DAMAGE * standing.size() / inside.size(), 0));
        });
    }

    private void beginJudgement() {
        walking = false;
        judging = JUDGEMENT_TICKS;
        nextJudgement = JUDGEMENT_PERIOD;
        nextSpell = Math.max(nextSpell, SPELL_TICKS);
        // Nothing else is on the ground now, or nobody could reach the shadows.
        blasts.clear();
        plans.clear();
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

    private void judge(List<Player> fighters) {
        List<Player> hidden = pillars.hide(fighters);
        sound(SPEAR_SOUND, 4, 0.6f);
        effects.hide(JUDGEMENT);
        for (Player player : fighters) if (!hidden.contains(player)) hurt(player, JUDGEMENT_DAMAGE, 0.6);
    }

    // -- The hovering sun

    private void tickSun(List<Player> fighters) {
        if (lying > 0) {
            lying--;
            return;
        }
        // Nothing pushes him out of the middle.
        Location home = home();
        setPos(home.getX(), getY(), home.getZ());
        if (beat < 0) return;
        for (Map.Entry<Power, GildedCrystal> entry : List.copyOf(crystals.entrySet())) {
            GildedCrystal crystal = entry.getValue();
            if (crystal.isAlive() && !crystal.isRemoved()) continue;
            crystals.remove(entry.getKey());
            sound(SHATTER_SOUND, 3, 0.6f);
        }
        if (crystals.isEmpty()) {
            fall();
            return;
        }
        Round now = Round.of(round);
        int left = now.ticks() - beat;
        if (left == SUNSET_TICKS) {
            gesture("sunset", 4);
            effects.show(JUDGEMENT);
            sound(TOLL, 4, 0.5f);
        }
        if (left <= 0) {
            sunset(fighters);
            return;
        }
        if (left > SUNSET_TICKS) for (Power power : crystals.keySet()) use(power, now);
        beat++;
    }

    private void use(Power power, Round now) {
        // As long as both of them are there, they take turns.
        boolean turns = !now.together() && crystals.containsKey(Power.SPEARS) && crystals.containsKey(Power.CROSS);
        boolean second = beat / TURN_TICKS % 2 == 1;
        int step = beat % TURN_TICKS;
        switch (power) {
            case BROOD -> {
                if (beat % 240 != 40) return;
                gesture("brood", 4);
                if (aid() != null) aid().callHelpers(round > 0 && beat == 40);
            }
            case SPEARS -> {
                if (turns ? second || step != 10 && step != 60 : step != 10) return;
                gesture("spears", 4);
                spears(1);
            }
            case CROSS -> {
                if (turns ? !second || step != 0 && step != CROSS_TICKS : beat % CROSS_TICKS != 0) return;
                if (crossed % 3 == 0) gesture("cross", 4);
                cross();
            }
            case SEAL -> {
                if (beat % 240 != 100) return;
                gesture("seal", 4);
                seals();
            }
            case BURDEN -> {
                if (beat % 240 != 160) return;
                gesture("burden", 4);
                burden();
            }
        }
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
        standBy();
        strike(Blasts.Area.circle(home(), SHOCK_RADIUS), SHOCK_TICKS, TelegraphVolume.WAVE, SHOCK_DAMAGE, FALL_SOUND);
        later(SHOCK_TICKS, this::placeCrystals);
    }

    private void placeCrystals() {
        List<Power> powers = Round.of(round).powers(aid() != null && aid().hasHelpers());
        for (int i = 0; i < powers.size(); i++) {
            // Every second place, and the others the next time.
            double angle = CRYSTAL_ANGLE + (2 * i + turn % 2) * 2 * Math.PI / CRYSTAL_PLACES;
            GildedCrystal crystal = crystal(powers.get(i), home().add(Math.cos(angle) * CRYSTAL_RADIUS, 0, Math.sin(angle) * CRYSTAL_RADIUS));
            if (crystal != null) crystals.put(powers.get(i), crystal);
        }
        turn++;
        beat = 0;
        sound(CRYSTAL_SOUND, 4, 0.7f);
    }

    private @Nullable GildedCrystal crystal(Power power, Location place) {
        NPCData data = Aether.getInstance().getCreatureManager().getByID(power.creature());
        if (data == null) {
            Aether.log("The Gilded has no crystal " + power.creature() + ", so he fights without it.");
            return null;
        }
        try {
            AetherBaseMob mob = QxlMobSpawner.create(data, place, mobLevel);
            if (!(mob instanceof GildedCrystal crystal)) throw new IllegalStateException(power.creature() + " has to be a GildedCrystal");
            crystal.setEncounterMob(true);
            crystal.addToWorld();
            LivingEntity entity = crystal.getBukkitLivingEntity();
            AttributeInstance health = entity.getAttribute(Attribute.MAX_HEALTH);
            health.setBaseValue(getMaxHealth() * CRYSTAL_HEALTH * VITALITY);
            entity.setHealth(health.getValue());
            return crystal;
        } catch (ReflectiveOperationException | RuntimeException exception) {
            Aether.log("Could not place the crystal " + power.creature() + ": " + exception);
            return null;
        }
    }

    /** They were too slow, and everything of this round begins again. */
    private void sunset(List<Player> fighters) {
        effects.hide(JUDGEMENT);
        sound(SPEAR_SOUND, 4, 0.6f);
        clearCrystals();
        stopMagic();
        fighters.forEach(player -> hurt(player, SUNSET_DAMAGE, 0));
        beginRound();
    }

    private void fall() {
        stopMagic();
        beat = -1;
        strike(Blasts.Area.circle(home(), FALL_RADIUS), FALL_TICKS, TelegraphVolume.WAVE, FALL_DAMAGE, FALL_SOUND);
        sound(AWAKE_SOUND, 3, 0.5f);
        if (aid() != null) aid().holdHelpers(FALL_TICKS - FALLING + SUN.staggerTicks());
        later(FALL_TICKS - FALLING, () -> {
            lying = SUN.staggerTicks();
            endScene();
            breakBreakbar();
        });
    }

    @Override
    protected void onBreakbarRecovered() {
        super.onBreakbarRecovered();
        if (getCurrentPhase() != THIRD || changing > 0) return;
        lying = 0;
        round++;
        beginRound();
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
            nextJudgement = JUDGEMENT_PERIOD;
            spells = 0;
            return;
        }
        pillars.breakAll();
        // The light carries him to the middle at once, as he hovers there anyway.
        Location home = home();
        setPos(home.getX(), home.getY(), home.getZ());
        changeForm(SUN);
        playScene("rise", RISE_TICKS + 1, 0);
        round = 0;
        later(RISE_TICKS, this::beginRound);
    }

    private void showOmen() {
        if (judging > 0) omen.show(Component.translatable("aether.gilded.judgement"), OmenBar.Mood.DANGER, (double) judging / JUDGEMENT_TICKS);
        else if (burden > 0) omen.show(Component.translatable("aether.gilded.burden"), OmenBar.Mood.DANGER, (double) burden / BURDEN_TICKS);
        else if (lying > 0) omen.show(Component.translatable("aether.gilded.fallen"), OmenBar.Mood.CHANCE, (double) lying / SUN.staggerTicks());
        else if (getCurrentPhase() == THIRD && beat >= 0) {
            int all = Round.of(round).ticks();
            boolean late = all - beat <= SUNSET_TICKS;
            omen.show(late ? Component.translatable("aether.gilded.sunset") : Component.translatable("aether.gilded.crystals", Component.text(crystals.size())),
                    late ? OmenBar.Mood.DANGER : OmenBar.Mood.CHANCE, (double) (all - beat) / all);
        } else omen.hide();
    }

    /** Everything on the ground fades, without hurting anybody. */
    private void stopMagic() {
        blasts.clear();
        plans.clear();
        shadows.forEach(Telegraph::close);
        shadows.clear();
        effects.hide(JUDGEMENT);
        omen.hide();
        burden = 0;
        judging = 0;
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
        pillars.restore();
        changing = 0;
        attacks = 0;
        spells = 0;
        round = 0;
        turn = 0;
        beat = -1;
        lying = 0;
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
        stopMagic();
        clearCrystals();
        if (pillars != null) pillars.clear();
    }
}
