package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.aether.combat.StrixSettings;
import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.api.EffectData;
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

/**
 * Her gaze. Her eyes glow, three tones sound, and at the third one whoever looks at her turns to porcelain for a while: they
 * cannot move and everything hurts more. Turning away is enough.
 */
final class StrixGaze implements Listener {

    /** From the beginning of her animation to the moment that counts. */
    static final int TICKS = 40;
    /** Ticks before that at which the tones sound. The last one is the moment itself. */
    private static final int TONE_GAP = 16;
    private static final Key[] TONES = {Key.key("aether", "strix.tone_3"), Key.key("aether", "strix.tone_2"), Key.key("aether", "strix.tone_1")};
    private static final Key EYES = Key.key("aether", "strix_gaze");
    private static final Key GLAZE = Key.key("aether", "strix_porcelain");
    private static final Key CAUGHT = Key.key("block.amethyst_block.place");
    private static final Key SHATTER = Key.key("block.decorated_pot.shatter");
    /** What keeps players from moving, dodging and casting. */
    private static final String STUN = "Stun";
    private static final int RAY_TICKS = 10;
    private static final Color EMBER = Color.fromRGB(0xFF9A1E);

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
    private double damage;
    /** Ticks until the moment that counts, or 0 if she does not gaze. */
    private int left;

    StrixGaze(@NotNull StrixBoss her, @NotNull StrixSettings.Gaze settings) {
        this.her = her;
        this.settings = settings;
        Bukkit.getPluginManager().registerEvents(this, Aether.getInstance());
    }

    /**
     * @param ticks  until the moment that counts
     * @param damage what it costs whoever is caught, as a share of their health
     */
    void begin(int ticks, double damage) {
        left = ticks;
        this.damage = damage;
    }

    boolean isComing() {
        return left > 0;
    }

    /** She does not gaze any more. Whoever is already caught stays like that. */
    void stop() {
        left = 0;
    }

    /** To be called every tick with everybody who takes part, after everything else has been written at the top of the screen. */
    void tick(@NotNull List<Player> players) {
        figures.entrySet().removeIf(entry -> {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && players.contains(player) && --entry.getValue().left > 0) {
                her.omen.tell(player, Component.translatable("aether.strix.porcelain"), OmenBar.Mood.DANGER, (double) entry.getValue().left / settings.porcelainTicks());
                return false;
            }
            free(player, entry.getValue());
            return true;
        });
        if (left <= 0) return;
        left--;
        if (left % TONE_GAP == 0 && left / TONE_GAP < TONES.length) her.play(TONES[left / TONE_GAP], 1.6f, 1);
        double share = Math.min(1, (double) left / TICKS);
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
        Location eyes = her.eyes();
        Vector ahead = her.facing().multiply(0.4), aside = new Vector(-ahead.getZ(), 0, ahead.getX());
        Particle.DustOptions light = new Particle.DustOptions(EMBER, (float) (1 + 2.5 * part));
        for (int side = -1; side <= 1; side += 2) {
            Location eye = eyes.clone().add(ahead).add(aside.clone().multiply(side));
            eye.getWorld().spawnParticle(Particle.DUST, eye, 2 + (int) (4 * part), 0.08, 0.08, 0.08, 0, light, true);
            if (left == 0) eye.getWorld().spawnParticle(Particle.FLAME, eye, 25, 0.1, 0.1, 0.1, 0.12, null, true);
        }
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

    private void turn(Player player) {
        EffectData stun = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(STUN);
        if (damage > 0) her.hurt(player, damage, 0);
        if (player.isDead() || !player.isValid()) return;
        if (stun != null) {
            player.addEffect(her.getBukkitLivingEntity(), stun, settings.porcelainTicks(), 1);
            // They have rolled through it, or nothing can stop them right now.
            if (!player.hasEffect(stun)) return;
        }
        player.setVelocity(new Vector());
        her.rays().stare(her.eyes(), player.getEyeLocation(), RAY_TICKS);
        her.effects.show(player, GLAZE, settings.porcelainTicks());
        her.play(CAUGHT, 1.2f, 0.6f);
        figures.put(player.getUniqueId(), new Figure(shell(player), settings.porcelainTicks()));
    }

    private void free(Player player, Figure figure) {
        for (BlockDisplay part : figure.shell) part.remove();
        if (player == null) return;
        her.effects.hide(player, GLAZE);
        EffectData stun = Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(STUN);
        if (stun != null) player.removeEffect(stun);
        player.getWorld().spawnParticle(Particle.BLOCK, player.getLocation().add(0, 1, 0), 60, 0.3, 0.6, 0.3, Material.SMOOTH_QUARTZ.createBlockData());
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
        double most = health == null ? Double.MAX_VALUE : health.getValue() * StrixSettings.Finale.MOST;
        // Nobody falls at once only because they are porcelain.
        event.setDamage(Math.max(event.getDamage(), Math.min(most, event.getDamage() * (1 + settings.porcelainMore()))));
    }

    /** Everybody is free again. */
    void clear() {
        stop();
        figures.forEach((id, figure) -> free(Bukkit.getPlayer(id), figure));
        figures.clear();
    }

    void close() {
        clear();
        HandlerList.unregisterAll(this);
    }
}
