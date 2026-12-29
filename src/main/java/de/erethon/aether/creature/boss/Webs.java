package de.erethon.aether.creature.boss;

import de.erethon.aether.Aether;
import de.erethon.aether.combat.BroodSettings;
import de.erethon.hecate.events.PlayerDodgeEvent;
import de.erethon.spellbook.api.EffectData;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Webs in the faces of players. They hide a part of the screen and slow down, until they fall off or a roll tears them off. */
final class Webs implements Listener {

    private static final String SLOW = "Slow";

    private static final class Web {
        private final ItemDisplay onHead;
        private int left;

        private Web(ItemDisplay onHead, int left) {
            this.onHead = onHead;
            this.left = left;
        }
    }

    private final LivingEntity boss;
    private final ScreenEffects effects;
    private final Key sight;
    private final int ticks;
    private final Map<UUID, Web> webs = new HashMap<>();

    Webs(@NotNull LivingEntity boss, @NotNull ScreenEffects effects, @NotNull BroodSettings settings) {
        this.boss = boss;
        this.effects = effects;
        sight = Key.key("aether", "web_" + settings.opacity().id());
        ticks = settings.webTicks();
        Bukkit.getPluginManager().registerEvents(this, Aether.getInstance());
    }

    private static @Nullable EffectData slow() {
        return Bukkit.getServer().getSpellbookAPI().getLibrary().getEffectByID(SLOW);
    }

    void cover(@NotNull Player player) {
        remove(player.getUniqueId());
        ItemDisplay onHead = Shots.show(face(player), Shots.Kind.SILK, 0.75f);
        onHead.setTeleportDuration(2);
        // They see the web on their screen, and this one would be in the way.
        player.hideEntity(Aether.getInstance(), onHead);
        webs.put(player.getUniqueId(), new Web(onHead, ticks));
        effects.show(player, sight, ticks);
        EffectData slow = slow();
        if (slow != null) player.addEffect(boss, slow, ticks, 1);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_COBWEB_PLACE, SoundCategory.HOSTILE, 1.5f, 0.6f);
    }

    private static Location face(Player player) {
        Location eyes = player.getEyeLocation();
        return eyes.add(eyes.getDirection().multiply(0.36));
    }

    /** To be called every tick with everybody who takes part. */
    void tick(@NotNull Collection<Player> players) {
        for (UUID id : List.copyOf(webs.keySet())) {
            Player player = Bukkit.getPlayer(id);
            Web web = webs.get(id);
            if (player == null || !players.contains(player) || --web.left <= 0) remove(id);
            else web.onHead.teleport(face(player));
        }
    }

    /** @return the share of the time that is left until it falls off, or 0 if there is none */
    double left(@NotNull Player player) {
        Web web = webs.get(player.getUniqueId());
        return web == null ? 0 : (double) web.left / ticks;
    }

    @EventHandler
    public void onDodge(PlayerDodgeEvent event) {
        Player player = event.getPlayer();
        if (!webs.containsKey(player.getUniqueId())) return;
        remove(player.getUniqueId());
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_COBWEB_BREAK, SoundCategory.HOSTILE, 1.5f, 0.9f);
        player.getWorld().spawnParticle(Particle.BLOCK, player.getEyeLocation(), 24, 0.3, 0.3, 0.3, Material.COBWEB.createBlockData());
    }

    private void remove(UUID id) {
        Web web = webs.remove(id);
        if (web == null) return;
        web.onHead.remove();
        Player player = Bukkit.getPlayer(id);
        if (player == null) return;
        effects.hide(player, sight);
        EffectData slow = slow();
        if (slow != null) player.removeEffect(slow);
    }

    void clear() {
        List.copyOf(webs.keySet()).forEach(this::remove);
    }

    void close() {
        clear();
        HandlerList.unregisterAll(this);
    }
}
