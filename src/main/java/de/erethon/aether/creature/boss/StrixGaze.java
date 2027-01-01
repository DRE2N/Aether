package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.aether.combat.StrixSettings;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.api.EffectData;
import de.erethon.spellbook.spells.vfx.BlockBurst;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import de.erethon.spellbook.spells.vfx.SkillLook;
import de.erethon.spellbook.spells.vfx.SkillModel;
import de.erethon.spellbook.spells.vfx.SkillVfx;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Her gaze. She raises her head, a tone sounds, her eyes glow, and a moment later whoever looks at her turns to porcelain for
 * a while: they cannot move, everything hurts more, and she throws feathers at them, however far away they are. Turning away
 * is enough.
 */
final class StrixGaze implements Listener {

    /** From the beginning of her animation to the moment that counts. */
    static final int TICKS = 40;
    private static final Key WARNS = Key.key("aether", "strix.tone_1");
    private static final Key COUNTS = Key.key("aether", "strix.tone_3");
    private static final Key EYES = Key.key("aether", "strix_gaze");
    private static final Key GLAZE = Key.key("aether", "strix_porcelain");
    private static final Key CAUGHT = Key.key("block.amethyst_block.place");
    private static final Key SHATTER = Key.key("block.decorated_pot.shatter");
    private static final Key THROWS = Key.key("entity.breeze.shoot");
    private static final Key PIERCES = Key.key("item.trident.hit");
    /** What keeps players from moving, dodging and casting. */
    private static final String STUN = "Stun";
    private static final int RAY_TICKS = 10;
    /** Thrown at everybody who is caught, evenly over the time they stand still. */
    private static final int FEATHERS = 3;
    private static final int FEATHER_FLIGHT = 6;
    private static final double CHEST = 1.1;
    /** Share of their health that porcelain can raise a single hit to. */
    private static final double MOST = 0.9;
    private static final Color EMBER = Color.fromRGB(0xFF9A1E);
    /** Of the light in each eye when it counts. */
    private static final double EYE_SIZE = 2.2;
    private static final double SEEN_FROM = 64;

    /** Somebody who is made of porcelain. */
    private static final class Figure {
        private final List<BlockDisplay> shell;
        private int left;

        private Figure(List<BlockDisplay> shell, int left) {
            this.shell = shell;
            this.left = left;
        }
    }

    private final StrixBoss her;
    private final StrixSettings.Gaze settings;
    private final Map<UUID, Figure> figures = new HashMap<>();
    private final Shots shots = new Shots();
    private final List<ItemDisplay> glowing = new ArrayList<>();
    /** Ticks until the moment that counts, or 0 if she does not gaze. */
    private int left;

    StrixGaze(@NotNull StrixBoss her, @NotNull StrixSettings.Gaze settings) {
        this.her = her;
        this.settings = settings;
        Bukkit.getPluginManager().registerEvents(this, Aether.getInstance());
    }

    /** @param ticks until the moment that counts */
    void begin(int ticks) {
        left = ticks;
    }

    boolean isComing() {
        return left > 0;
    }

    /** She does not gaze any more. Whoever is already caught stays like that. */
    void stop() {
        left = 0;
        dim();
    }

    /** To be called every tick with everybody who takes part, after everything else has been written at the top of the screen. */
    void tick(@NotNull List<Player> players) {
        shots.tick();
        List<Player> pierced = new ArrayList<>();
        figures.entrySet().removeIf(entry -> {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && players.contains(player) && --entry.getValue().left > 0) {
                if (settings.damage() > 0 && arrives(player, settings.porcelainTicks() - entry.getValue().left)) pierced.add(player);
                her.omen.tell(player, Component.translatable("aether.strix.porcelain"), OmenBar.Mood.DANGER, (double) entry.getValue().left / settings.porcelainTicks());
                return false;
            }
            free(player, entry.getValue());
            return true;
        });
        // Whoever falls to one of them may end the fight.
        pierced.forEach(this::pierce);
        if (left <= 0) return;
        left--;
        // Until then only her head tells what is coming.
        if (left > settings.warningTicks()) return;
        if (left == settings.warningTicks()) her.play(WARNS, 2, 1);
        if (left == 0) her.play(COUNTS, 1.4f, 1);
        double share = (double) left / settings.warningTicks();
        glow(1 - share);
        for (Player player : players) {
            if (figures.containsKey(player.getUniqueId())) continue;
            boolean caught = isLooking(player);
            if (left == 0) {
                if (caught) turn(player);
                continue;
            }
            // Everybody sees right away whether they have turned far enough.
            if (caught) her.effects.show(player, EYES, 2);
            her.omen.tell(player, Component.translatable(caught ? "aether.strix.gaze" : "aether.strix.gaze.safe"), caught ? OmenBar.Mood.DEADLY : OmenBar.Mood.CHANCE, share);
        }
    }

    /** Her eyes have to be seen from the other side of the hall. */
    private void glow(double part) {
        LivingEntity body = her.getBukkitLivingEntity();
        SkillLook painted = SkillLook.painted(body);
        float size = (float) (EYE_SIZE * (0.3 + 0.7 * part));
        Location eyes = her.eyes();
        Vector ahead = her.facing().multiply(0.4), aside = new Vector(-ahead.getZ(), 0, ahead.getX());
        for (int side = -1; side <= 1; side += 2) {
            Location eye = eyes.clone().add(ahead).add(aside.clone().multiply(side));
            PlainParticles.show(body, eye, SEEN_FROM, viewer -> {
                viewer.spawnParticle(Particle.DUST, eye, 2 + (int) (4 * part), 0.08, 0.08, 0.08, 0, new Particle.DustOptions(EMBER, (float) (1 + 2.5 * part)), true);
                if (left == 0) viewer.spawnParticle(Particle.FLAME, eye, 25, 0.1, 0.1, 0.1, 0.12, null, true);
            });
            int number = side < 0 ? 0 : 1;
            if (glowing.size() <= number) glowing.add(SkillModel.spawn(painted, eye, "bladeweaver", "flare", size));
            else {
                SkillVfx.move(glowing.get(number), eye);
                SkillModel.pose(glowing.get(number), new Vector3f(), new Vector3f(size), new Quaternionf(), 1);
            }
            if (left == 0) SkillModel.scatter(painted, eye, null, "bladeweaver", "flame", 5, 1.6, 1, 0.9f, 10);
        }
        if (left == 0) dim();
    }

    private void dim() {
        glowing.forEach(ItemDisplay::remove);
        glowing.clear();
    }

    private boolean isLooking(Player player) {
        Location eyes = player.getEyeLocation();
        return isCaught(eyes.getDirection(), her.eyes().toVector().subtract(eyes.toVector()), settings.angle());
    }

    /**
     * @param look  where a player looks
     * @param way   from their eyes to hers
     * @param angle degrees between both from which on they are safe
     */
    static boolean isCaught(@NotNull Vector look, @NotNull Vector way, double angle) {
        return way.lengthSquared() < 1e-6 || Math.toDegrees(look.angle(way)) < angle;
    }

    /** @return the ticks after somebody has turned to porcelain at which a feather hits them */
    static @NotNull List<Integer> feathers(int porcelainTicks) {
        return IntStream.rangeClosed(1, FEATHERS).mapToObj(feather -> porcelainTicks * feather / (FEATHERS + 1)).toList();
    }

    /** She throws each feather a little before it arrives. */
    private boolean arrives(Player player, int age) {
        List<Integer> feathers = feathers(settings.porcelainTicks());
        if (feathers.contains(age + FEATHER_FLIGHT)) {
            shots.fly(Shots.Kind.FEATHER, her.eyes(), player.getLocation().add(0, CHEST, 0), FEATHER_FLIGHT, 0);
            her.play(THROWS, 1.2f, 1.2f);
        }
        return feathers.contains(age);
    }

    private void pierce(Player player) {
        if (player.isDead() || !player.isValid()) return;
        her.nip(player, "gaze", settings.damage() / FEATHERS);
        player.getWorld().playSound(Sound.sound(PIERCES, Sound.Source.HOSTILE, 1.4f, 0.8f), player);
        BlockBurst.show(player, player.getLocation().add(0, CHEST, 0), Material.SMOOTH_QUARTZ, 20, 0.3, 0.4);
    }

    private void turn(Player player) {
        EffectData stun = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(STUN);
        if (stun != null) {
            player.addEffect(her.getBukkitLivingEntity(), stun, settings.porcelainTicks(), 1);
            // They have rolled through it, or nothing can stop them right now.
            if (!player.hasEffect(stun)) return;
        }
        player.setVelocity(new Vector());
        her.rays().stare(her.eyes(), player.getEyeLocation(), RAY_TICKS);
        her.effects.show(player, GLAZE, settings.porcelainTicks());
        her.play(CAUGHT, 1.2f, 0.6f);
        her.chase(player);
        figures.put(player.getUniqueId(), new Figure(shell(player), settings.porcelainTicks()));
    }

    private void free(Player player, Figure figure) {
        for (BlockDisplay part : figure.shell) part.remove();
        if (player == null) return;
        her.effects.hide(player, GLAZE);
        EffectData stun = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(STUN);
        if (stun != null) player.removeEffect(stun);
        BlockBurst.show(player, player.getLocation().add(0, 1, 0), Material.SMOOTH_QUARTZ, 60, 0.3, 0.6);
        player.getWorld().playSound(Sound.sound(SHATTER, Sound.Source.HOSTILE, 1.5f, 0.8f), player);
    }

    /** White porcelain with blue bands around them. They do not see it themselves, or it would be in their face. */
    private static List<BlockDisplay> shell(Player player) {
        List<BlockDisplay> shell = new ArrayList<>();
        shell.add(part(player, Material.SMOOTH_QUARTZ, 0.62f, 0.72f, 0.42f, 0));
        shell.add(part(player, Material.LAPIS_BLOCK, 0.66f, 0.07f, 0.46f, 0.06f));
        shell.add(part(player, Material.SMOOTH_QUARTZ, 1.04f, 0.74f, 0.44f, 0.7f));
        shell.add(part(player, Material.LAPIS_BLOCK, 1.07f, 0.07f, 0.47f, 0.82f));
        shell.add(part(player, Material.LAPIS_BLOCK, 1.07f, 0.05f, 0.47f, 1.28f));
        shell.add(part(player, Material.SMOOTH_QUARTZ, 0.62f, 0.6f, 0.62f, 1.4f));
        return shell;
    }

    private static BlockDisplay part(Player player, Material material, float width, float height, float depth, float up) {
        Location place = player.getLocation();
        place.setPitch(0);
        BlockDisplay part = place.getWorld().spawn(place, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.setBlock(material.createBlockData());
            display.setTransformation(new Transformation(new Vector3f(-width / 2, up, -depth / 2), new Quaternionf(), new Vector3f(width, height, depth), new Quaternionf()));
        });
        player.hideEntity(Aether.getInstance(), part);
        return part;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !figures.containsKey(player.getUniqueId())) return;
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        double most = health == null ? Double.MAX_VALUE : health.getValue() * MOST;
        // Nobody falls at once only because they are porcelain.
        event.setDamage(Math.max(event.getDamage(), Math.min(most, event.getDamage() * (1 + settings.porcelainMore()))));
    }

    /** Everybody is free again. */
    void clear() {
        stop();
        figures.forEach((id, figure) -> free(Bukkit.getPlayer(id), figure));
        figures.clear();
        shots.clear();
    }

    void close() {
        clear();
        HandlerList.unregisterAll(this);
    }
}
