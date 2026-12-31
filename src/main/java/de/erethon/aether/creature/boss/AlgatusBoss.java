package de.erethon.aether.creature.boss;

import de.erethon.aether.combat.CryptSettings;
import de.erethon.aether.creature.NPCData;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.api.EffectData;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.aoe.telegraph.TelegraphVolume;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static de.erethon.aether.creature.boss.AlgatusMoves.*;

/**
 * Algatus, the necromancer below the cathedral of Rotterswall. He raises the knights in their graves, chains the players to
 * each other and discharges the orb he carries. At half of his health he dies and rises again as Skarul, an abomination
 * that screams, sets the floor on fire so that only the tomb slabs are safe, lets magic rain and binds its own soul to one
 * player, who then takes all the damage that it takes. Each of the two has a bar of its own.
 */
public class AlgatusBoss extends ActionBoss {

    private static final Key RAISE_SOUND = Key.key("entity.evoker.prepare_summon");
    private static final Key CHAIN_SOUND = Key.key("block.chain.place");
    private static final Key BOLT_SOUND = Key.key("entity.evoker.cast_spell");
    private static final Key CHARGE_SOUND = Key.key("block.beacon.power_select");
    private static final Key WAVE_SOUND = Key.key("entity.generic.explode");
    private static final Key DEATH_SOUND = Key.key("entity.wither.death");
    private static final Key CHANGE_SOUND = Key.key("block.respawn_anchor.deplete");
    private static final Key SCREAM_SOUND = Key.key("entity.warden.roar");
    private static final Key FLOOR_SOUND = Key.key("item.firecharge.use");
    private static final Key IGNITE_SOUND = Key.key("entity.generic.explode");
    private static final Key BURN_SOUND = Key.key("block.fire.ambient");
    private static final Key QUENCH_SOUND = Key.key("block.fire.extinguish");
    private static final Key RAIN_SOUND = Key.key("entity.blaze.shoot");
    private static final Key BOND_SOUND = Key.key("block.respawn_anchor.charge");

    private static final Component SKARUL_NAME = Component.translatable().key("aether.crypt.skarul").fallback("Skarul, die Abscheulichkeit").build();
    private static final Color MAGENTA = Color.fromRGB(0xD838E0);

    private static final double VITALITY = 2;
    private static final double POSTURE = 0.13;
    private static final int RISE_TICKS = 84;
    private static final double HALF = 0.5;

    private static final int RAISE_PERIOD = 900;
    /** He only raises new knights when no more than that many are left. */
    private static final int FEW_KNIGHTS = 3;
    private static final int CHAINS_PERIOD = 700;
    private static final int FIRST_CHAINS = 300;
    private static final int BOLTS_PERIOD = 160;
    private static final int DISCHARGE_PERIOD = 800;
    private static final int FIRST_DISCHARGE = 500;
    private static final double BOLT_SPEED = 0.75;
    private static final double BOLT_RADIUS = 0.7;
    private static final int BOLT_TICKS = 60;
    private static final double BOLT_DAMAGE = 0.13;
    private static final double DISCHARGE_DAMAGE = 0.02;
    private static final double WAVE_DAMAGE = 0.6;
    private static final double WAVE_PUSH = 0.8;

    private static final int DEATH_TICKS = 110;
    /** Shortly before the animation ends, or he would get up again before his body changes. */
    private static final int CHANGES_AT = 108;
    private static final int LIGHT_AT = 70;
    private static final int SKARUL_RISE = 70;

    private static final double SCREAM_DAMAGE = 0.15;
    private static final String WEAKNESS = "Weakness";
    private static final int WEAKNESS_STACKS = 2;
    private static final int WEAKNESS_TICKS = 120;
    private static final int FLOOR_PERIOD = 700;
    private static final int FIRST_FLOOR = 240;
    private static final double FLOOR_DAMAGE = 0.7;
    private static final double BURN_DAMAGE = 0.08;
    private static final int EMBERS_GAP = 10;
    private static final int EMBERS = 60;
    private static final double SLAB_GLOW = 2;
    private static final int RAIN_PERIOD = 360;
    private static final double RAIN_RADIUS = 1.8;
    private static final int RAIN_WARNING = 26;
    private static final double RAIN_DAMAGE = 0.39;
    private static final int BOND_PERIOD = 800;
    private static final int FIRST_BOND = 560;

    private record Later(int at, Runnable what) {
    }

    private final CryptSettings settings;
    /** What lies on the ground and ends as soon as he is broken. */
    private final Blasts ground = new Blasts();
    private final Blasts rain = new Blasts();
    private final Bolts bolts = new Bolts();
    private final List<CryptKnight> knights = new ArrayList<>();
    private final List<Location> graves = new ArrayList<>();
    private final List<Later> plans = new ArrayList<>();
    private final List<Telegraph> graveMarks = new ArrayList<>();
    private final List<Telegraph> floorMarks = new ArrayList<>();
    private @Nullable Chains chains;
    private @Nullable SoulBond bond;
    private List<Player> players = List.of();
    private int raiseIn;
    private int chainsIn;
    private int boltsIn;
    private int dischargeIn;
    private int floorIn;
    private int rainIn;
    private int bondIn;
    /** Ticks until he gets his other body, or 0. */
    private int changing;
    /** The frame of the move that was last seen. */
    private int frame;
    private String acting = "";
    private boolean discharging;
    /** Whether the floor is about to burn or burns. */
    private boolean flooring;
    /** Drops of the rain that are still up in the air. */
    private int falling;

    protected AlgatusBoss(EntityType<? extends Mob> type, Level world) {
        super(type, world);
        settings = CryptSettings.of(null);
    }

    public AlgatusBoss(NPCData data, World world) {
        this(data, world, null);
    }

    public AlgatusBoss(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel, ALGATUS);
        settings = CryptSettings.of(data.getCfg());
        phaseThresholds = new double[]{HALF};
        postureShare = POSTURE / VITALITY;
        resetCountdowns();
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        chains = new Chains(this, settings);
        bond = new SoulBond(this, settings);
    }

    @Override
    protected int riseTicks() {
        return RISE_TICKS;
    }

    @Override
    protected double vitality() {
        return VITALITY;
    }

    @Override
    public double barShare() {
        double health = getHealth() / getMaxHealth();
        if (getCurrentPhase() == 0) return Math.clamp((health - HALF) / (1 - HALF), 0, 1);
        return changing > 0 ? 0 : Math.clamp(health / HALF, 0, 1);
    }

    @Override
    public Component barName() {
        return form() == SKARUL ? SKARUL_NAME : super.barName();
    }

    @Override
    public boolean owns(@NotNull org.bukkit.entity.Entity entity) {
        return knights.stream().anyMatch(knight -> knight.getUUID().equals(entity.getUniqueId()));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount, CraftPDamageType type) {
        float before = getHealth();
        boolean hurt = super.hurtServer(level, source, amount, type);
        if (bond != null) bond.takes((before - getHealth()) * vitality());
        return hurt;
    }

    private void resetCountdowns() {
        raiseIn = 0;
        chainsIn = FIRST_CHAINS;
        boltsIn = BOLTS_PERIOD;
        dischargeIn = FIRST_DISCHARGE;
        floorIn = FIRST_FLOOR;
        rainIn = RAIN_PERIOD;
        bondIn = FIRST_BOND;
    }

    private void later(int ticks, Runnable what) {
        plans.add(new Later(tickCount + ticks, what));
    }

    @Override
    protected void onFight(@NotNull List<Player> fighters) {
        players = fighters;
        for (Later plan : List.copyOf(plans)) if (plan.at <= tickCount && plans.remove(plan)) plan.what.run();
        ground.tick(fighters);
        rain.tick(fighters);
        bolts.tick(fighters);
        Location chest = getBukkitEntity().getLocation().add(0, 1.8 * size(), 0);
        chains.tick(fighters, chest);
        bond.tick(fighters, chest);
        knights.removeIf(knight -> knight.isRemoved() || knight.isDeadOrDying());
        knights.forEach(knight -> knight.hunt(this, fighters));
        if (changing > 0) {
            tickChange();
            return;
        }
        if (!isInScene() && !isBreakbarBroken()) {
            raiseIn--;
            chainsIn--;
            boltsIn--;
            dischargeIn--;
            floorIn--;
            rainIn--;
            bondIn--;
        }
        showOmen();
    }

    @Override
    protected @Nullable String nextMove(double distance) {
        if (form() == SKARUL) {
            if (floorIn <= 0) return "floor";
            if (rainIn <= 0) return "rain";
            return bondIn <= 0 ? "bond" : null;
        }
        if (raiseIn <= 0 && knights.size() <= FEW_KNIGHTS) return "raise";
        if (dischargeIn <= 0 && !chains.isHeld()) return "discharge";
        if (chainsIn <= 0) return "chains";
        return boltsIn <= 0 ? "bolts" : null;
    }

    @Override
    protected void onMove(@NotNull BossMove move, int frame) {
        this.frame = frame;
        acting = move.animation();
        // Whatever another move has left on the ground, for example when somebody tests one.
        if (frame == 0) stopGround();
        switch (acting) {
            case "raise" -> raise(frame);
            case "chains" -> {
                if (frame == 0) chainsIn = CHAINS_PERIOD;
                if (frame != CHAINS_THROWN) return;
                sound(CHAIN_SOUND, 3, 0.6f);
                chains.cast(players);
            }
            case "bolts" -> {
                if (frame == 0) boltsIn = BOLTS_PERIOD;
                if (SHOTS.contains(frame)) shoot();
            }
            case "discharge" -> discharge(frame);
            case "scream" -> {
                if (frame == move.strikes().getFirst().tick() - 4) sound(SCREAM_SOUND, 2.5f, 1.2f);
            }
            case "floor" -> floor(frame);
            case "rain" -> {
                if (frame == 0) rainIn = RAIN_PERIOD;
                int shot = frame - RAIN_FROM;
                if (shot >= 0 && shot % RAIN_GAP == 0 && shot / RAIN_GAP < RAIN_COUNT) shootUp(shot / RAIN_GAP);
            }
            case "bond" -> {
                if (frame == 0) bondIn = BOND_PERIOD;
                if (frame != BOND_AT) return;
                sound(BOND_SOUND, 3, 0.6f);
                bond.cast(players);
            }
            default -> { }
        }
    }

    // -- Algatus

    private void raise(int frame) {
        if (frame == 0) {
            raiseIn = RAISE_PERIOD;
            closeMarks(graveMarks);
            graves.clear();
        }
        if (frame == GRAVES_MARKED) {
            sound(RAISE_SOUND, 3, 0.6f);
            int count = settings.knights() - knights.size();
            if (count <= 0) return;
            graves.addAll(ring(home(), count, KNIGHT_RING));
            for (Location grave : graves) {
                graveMarks.add(Telegraph.circle(grave, 1.2).by(getBukkitLivingEntity()).style(TelegraphStyle.SHADOW).charge(KNIGHTS_RISE - GRAVES_MARKED).show());
            }
        }
        if (frame == KNIGHTS_RISE) {
            for (Location grave : graves) {
                if (knights.size() >= settings.knights()) break;
                CryptKnight knight = helper("Crypt_Knight", CryptKnight.class, grave, settings.knightHealth());
                if (knight != null) knights.add(knight);
            }
            graves.clear();
        }
    }

    /** The orb above his left hand. */
    private Location orb() {
        Vector facing = facing();
        return getBukkitEntity().getLocation().add(facing.getZ(), 4, -facing.getX());
    }

    private void shoot() {
        sound(BOLT_SOUND, 2, 1.2f);
        Location orb = orb();
        // Players who stand together must not get two of them at once.
        Set<UUID> hit = new HashSet<>();
        for (Player player : players) {
            Vector way = player.getLocation().add(0, 1.2, 0).toVector().subtract(orb.toVector());
            bolts.fly(Bolts.Kind.MAGIC, orb, way, BOLT_SPEED, BOLT_RADIUS, BOLT_TICKS, struck -> {
                if (hit.add(struck.getUniqueId())) enchant(struck, BOLT_DAMAGE);
            });
        }
    }

    private void discharge(int frame) {
        if (frame == 0) dischargeIn = DISCHARGE_PERIOD;
        Location middle = getBukkitEntity().getLocation();
        if (frame == DISCHARGE_FROM) {
            discharging = true;
            sound(CHARGE_SOUND, 3, 0.5f);
            // As far as the wave at the end reaches, not only as far as it hurts until then.
            ground.pool(getBukkitLivingEntity(), Blasts.Area.circle(middle, WAVE_RADIUS), TelegraphStyle.SHADOW, WAVE_AT - DISCHARGE_FROM, inside -> { });
        }
        if (!discharging) return;
        if (frame <= DISCHARGE_UNTIL && (frame - DISCHARGE_FROM) % DISCHARGE_GAP == 0) {
            dust(orb(), 30, 1);
            for (Player player : players) if (isWithin(player, middle, DISCHARGE_RADIUS)) enchant(player, DISCHARGE_DAMAGE);
        }
        if (frame == WAVE_AT) wave(middle);
    }

    private void wave(Location middle) {
        discharging = false;
        sound(WAVE_SOUND, 4, 0.6f);
        Telegraph.circle(middle, WAVE_RADIUS).by(getBukkitLivingEntity()).aura().style(TelegraphStyle.SHADOW).volume(TelegraphVolume.WAVE).strike(12).show();
        for (Player player : players) {
            if (!isWithin(player, middle, WAVE_RADIUS) || !enchant(player, WAVE_DAMAGE)) continue;
            Vector away = player.getLocation().toVector().subtract(middle.toVector()).setY(0);
            if (away.lengthSquared() > 0.01) player.setVelocity(away.normalize().multiply(WAVE_PUSH).setY(0.25));
        }
    }

    private static boolean isWithin(Player player, Location middle, double radius) {
        return Blasts.Area.circle(middle, radius).hits(player);
    }

    // -- The change

    @Override
    protected void onPhaseStart(int phase) {
        super.onPhaseStart(phase);
        stopMagic();
        knights.forEach(CryptKnight::perish);
        knights.clear();
        changing = CHANGES_AT;
        playScene("death", CHANGES_AT + SKARUL_RISE, 4);
        sound(DEATH_SOUND, 3, 0.7f);
    }

    private void tickChange() {
        if (--changing == 0) {
            change();
            return;
        }
        int tick = CHANGES_AT - changing;
        if (tick < LIGHT_AT) return;
        if (tick == LIGHT_AT) {
            sound(CHANGE_SOUND, 4, 0.5f);
            Telegraph.circle(getBukkitEntity().getLocation(), 3).by(getBukkitLivingEntity()).aura().style(TelegraphStyle.SHADOW)
                    .volume(TelegraphVolume.PILLAR).charge(DEATH_TICKS - LIGHT_AT).lasting(10).show();
        }
        if (tick % 4 == 0) {
            dust(orb(), 40, 0.6);
            dust(getBukkitEntity().getLocation().add(0, 1.5, 0), 60, 1.2);
        }
    }

    private void change() {
        changing = 0;
        resetCountdowns();
        changeForm(SKARUL);
        playScene("rise", SKARUL_RISE, 0);
        sound(SCREAM_SOUND, 4, 0.7f);
    }

    private static void dust(Location place, int count, double wide) {
        place.getWorld().spawnParticle(Particle.DUST, place, count, wide, wide, wide, new Particle.DustOptions(MAGENTA, 1.8f));
    }

    // -- Skarul

    @Override
    protected void onStrike(@NotNull BossMove move, @NotNull Strike strike, @NotNull Location impact) {
        if (!move.animation().equals("scream")) return;
        EffectData weakness = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(WEAKNESS);
        Vector facing = facing();
        for (Player player : players) {
            Vector way = player.getLocation().toVector().subtract(impact.toVector());
            if (Math.abs(way.getY()) > 3) continue;
            way.setY(0).multiply(1 / size());
            if (!strike.hits(way.dot(facing), way.getX() * facing.getZ() - way.getZ() * facing.getX())) continue;
            if (enchant(player, SCREAM_DAMAGE) && weakness != null) player.addEffect(getBukkitLivingEntity(), weakness, WEAKNESS_TICKS, WEAKNESS_STACKS);
        }
    }

    private void floor(int frame) {
        Location home = home();
        if (frame == 0) {
            floorIn = FLOOR_PERIOD;
            flooring = true;
            floorMarks.add(Telegraph.circle(home, ARENA).by(getBukkitLivingEntity()).style(TelegraphStyle.PYRE).timer().charge(FLOOR_BURNS).show());
            for (int tomb : TOMBS) {
                Location slab = at(home, tomb, TOMB_RADIUS).add(0, 1, 0);
                floorMarks.add(Telegraph.circle(slab, SLAB_GLOW).by(getBukkitLivingEntity()).aura().style(TelegraphStyle.BULWARK).lasting(FLOOR_UNTIL).show());
            }
        }
        if (!flooring) return;
        if (frame == FLOOR_BURNS) {
            play(players, FLOOR_SOUND, 1.4f, 0.5f);
            play(players, IGNITE_SOUND, 0.9f, 0.7f);
            Telegraph.circle(home, ARENA).by(getBukkitLivingEntity()).aura().style(TelegraphStyle.PYRE).volume(TelegraphVolume.WAVE).strike(12).show();
            for (Player player : players) if (isOnFloor(player)) enchant(player, FLOOR_DAMAGE);
            ground.burn(getBukkitLivingEntity(), Blasts.Area.circle(home, ARENA), FLOOR_UNTIL - FLOOR_BURNS,
                    hit -> hit.stream().filter(this::isOnFloor).forEach(player -> enchant(player, BURN_DAMAGE)));
        }
        if (frame >= FLOOR_BURNS && frame < FLOOR_UNTIL && (frame - FLOOR_BURNS) % EMBERS_GAP == 0) {
            play(players, BURN_SOUND, 1.4f, 0.8f);
            embers(home);
        }
        if (frame == FLOOR_UNTIL) {
            play(players, QUENCH_SOUND, 0.8f, 0.7f);
            flooring = false;
            closeMarks(floorMarks);
        }
    }

    /** Sparks and flames that leap out of the whole floor, also for those without the resource pack. */
    private static void embers(Location home) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < EMBERS; i++) {
            Location place = at(home, random.nextDouble(360), ARENA * Math.sqrt(random.nextDouble())).add(0, 0.15, 0);
            place.getWorld().spawnParticle(Particle.FLAME, place, 3, 0.3, 0.2, 0.3, 0.03);
            if (i % 3 == 0) place.getWorld().spawnParticle(Particle.LAVA, place, 1);
        }
    }

    private boolean isOnFloor(Player player) {
        Location home = home();
        return burns(player.getY() - home.getY()) && Math.hypot(player.getX() - home.getX(), player.getZ() - home.getZ()) <= ARENA;
    }

    /** One goes up, and later one comes down on somebody. */
    private void shootUp(int number) {
        sound(RAIN_SOUND, 2, 0.6f + 0.025f * number);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        bolts.fly(Bolts.Kind.MAGIC, orb(), new Vector(random.nextDouble(-0.3, 0.3), 1, random.nextDouble(-0.3, 0.3)), 1, 0, 20, struck -> { });
        falling++;
        later(RAIN_FALLS + number * RAIN_FALL_GAP - (RAIN_FROM + number * RAIN_GAP), this::drop);
    }

    private void drop() {
        falling--;
        if (players.isEmpty()) return;
        Player target = players.get(ThreadLocalRandom.current().nextInt(players.size()));
        rain.strike(getBukkitLivingEntity(), Blasts.Area.circle(target.getLocation(), RAIN_RADIUS), TelegraphStyle.SHADOW, RAIN_WARNING, TelegraphVolume.PILLAR,
                hit -> hit.forEach(player -> enchant(player, RAIN_DAMAGE)));
    }

    // -- What the players are told

    private void showOmen() {
        Player bound = bond.bound();
        boolean casting = isAttacking();
        if (discharging) {
            omen.show(Component.translatable("aether.crypt.discharge"), OmenBar.Mood.DEADLY, (double) (WAVE_AT - frame) / (WAVE_AT - DISCHARGE_FROM));
        } else if (flooring) {
            boolean burning = frame >= FLOOR_BURNS;
            double share = burning ? (double) (FLOOR_UNTIL - frame) / (FLOOR_UNTIL - FLOOR_BURNS) : (double) (FLOOR_BURNS - frame) / FLOOR_BURNS;
            omen.show(Component.translatable(burning ? "aether.crypt.floor.burning" : "aether.crypt.floor"), OmenBar.Mood.DEADLY, share);
            for (Player player : players) if (!isOnFloor(player)) omen.tell(player, Component.translatable("aether.crypt.floor.safe"), OmenBar.Mood.DONE, share);
        } else if (bound != null && bond.isWarning()) {
            omen.show(Component.translatable("aether.crypt.bond.soon", bound.name()), OmenBar.Mood.DANGER, bond.share());
        } else if (bound != null) {
            omen.show(Component.translatable("aether.crypt.bond.other", bound.name()), OmenBar.Mood.DANGER, bond.share());
            omen.tell(bound, Component.translatable("aether.crypt.bond.you"), OmenBar.Mood.DEADLY, bond.share());
        } else if (chains.isHeld()) {
            omen.show(Component.translatable("aether.crypt.chains"), OmenBar.Mood.DANGER, chains.share());
        } else if (falling > 0 || !rain.isEmpty()) {
            omen.show(Component.translatable("aether.crypt.rain"), OmenBar.Mood.DANGER, 1);
        } else if (casting && acting.equals("raise") && frame < KNIGHTS_RISE) {
            omen.show(Component.translatable("aether.crypt.knights"), OmenBar.Mood.DANGER, (double) (KNIGHTS_RISE - frame) / KNIGHTS_RISE);
        } else omen.hide();
    }

    // -- Beginning and end

    private static void closeMarks(List<Telegraph> marks) {
        marks.forEach(Telegraph::close);
        marks.clear();
    }

    /** The discharge and the burning floor end with the move that makes them. */
    private void stopGround() {
        discharging = false;
        flooring = false;
        ground.clear();
        closeMarks(floorMarks);
    }

    /** Everything he has cast fades, without hurting anybody. */
    private void stopMagic() {
        stopGround();
        closeMarks(graveMarks);
        graves.clear();
        plans.clear();
        falling = 0;
        rain.clear();
        bolts.clear();
        if (chains != null) chains.clear();
        if (bond != null) bond.clear();
        omen.hide();
    }

    private void discardKnights() {
        for (CryptKnight knight : knights) if (!knight.isRemoved()) knight.remove(Entity.RemovalReason.DISCARDED);
        knights.clear();
    }

    @Override
    protected void onBreakbarBroken() {
        super.onBreakbarBroken();
        stopGround();
        closeMarks(graveMarks);
        graves.clear();
    }

    @Override
    protected void onNobodyLeft() {
        stopMagic();
        discardKnights();
        if (isAttacking()) holdBack(0);
    }

    @Override
    protected void onReset() {
        stopMagic();
        discardKnights();
        changing = 0;
        resetCountdowns();
    }

    /** Knows "skarul", which changes him at once, and the moves of both bodies, for which he takes the one they belong to. */
    @Override
    public boolean rehearse(@NotNull String part) {
        BossForm wanted = part.equals("skarul") || knows(SKARUL, part) ? SKARUL : ALGATUS;
        if (!part.equals("skarul") && !knows(wanted, part)) return false;
        if (changing > 0 || form() != wanted) {
            stopMagic();
            discardKnights();
            changing = 0;
            // With less health than that he would change again at once.
            if (wanted == ALGATUS) setHealth(getMaxHealth());
            skipToPhase(wanted == SKARUL ? 1 : 0);
            if (part.equals("skarul")) {
                change();
                return true;
            }
            resetCountdowns();
            if (form() != wanted) changeForm(wanted);
        } else if (part.equals("skarul")) return true;
        endScene();
        begin(part, 5);
        return true;
    }

    private static boolean knows(BossForm form, String animation) {
        return form.moves().stream().anyMatch(move -> move.animation().equals(animation));
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (!isDeadOrDying()) return;
        knights.forEach(CryptKnight::perish);
        knights.clear();
        end();
    }

    @Override
    public void onRemoval(Entity.RemovalReason reason) {
        super.onRemoval(reason);
        end();
    }

    private void end() {
        stopMagic();
        discardKnights();
        if (chains != null) chains.close();
    }
}
