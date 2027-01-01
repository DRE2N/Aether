package de.erethon.aether.creature.boss;

import de.erethon.hecate.ui.OmenBar;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import de.erethon.spellbook.spells.vfx.SkillLook;
import de.erethon.spellbook.spells.vfx.SkillModel;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The end of her verdict: a circle with a skull follows somebody, stands still and kills whoever is inside. They have to
 * carry it away from the others. Whoever keeps running gets out of it without a roll, and whoever stands still has to roll.
 */
final class StrixSentence {

    private static final Key LANDS = Key.key("item.mace.smash_ground_heavy");
    private static final Key STOPS = Key.key("block.bell.use");
    static final int FOLLOWS = 50;
    static final int STAYS = 14;
    static final double RADIUS = 3;
    /** More than anybody has. */
    private static final double DEADLY = 5;

    private final StrixBoss her;
    private final Telegraph mark;
    private Player victim;
    private Location place;
    private int left = FOLLOWS + STAYS;

    StrixSentence(@NotNull StrixBoss her, @NotNull Player victim) {
        this.her = her;
        this.victim = victim;
        place = below(victim);
        mark = Telegraph.circle(place, RADIUS).by(her.getBukkitLivingEntity()).style(TelegraphStyle.DOOM).timer().charge(left).show();
    }

    private Location below(Player player) {
        Location below = player.getLocation();
        below.setY(her.middle().getY());
        return below;
    }

    /** @return whether it is over */
    boolean tick(@NotNull List<Player> players) {
        left--;
        double share = (double) left / (FOLLOWS + STAYS);
        her.omen.show(Component.translatable("aether.strix.sentence"), OmenBar.Mood.DEADLY, share);
        if (left >= STAYS) {
            // It does not let go because somebody has fallen.
            if (!players.contains(victim)) victim = players.getFirst();
            place = below(victim);
            mark.move(place);
            her.omen.tell(victim, Component.translatable("aether.strix.sentence.you"), OmenBar.Mood.DEADLY, share);
        }
        if (left == STAYS) her.play(STOPS, 2, 0.5f);
        if (left > 0) return false;
        her.play(LANDS, 1.4f, 0.5f);
        Location struck = place.clone().add(0, 0.5, 0);
        PlainParticles.show(her.getBukkitLivingEntity(), struck, viewer -> viewer.spawnParticle(Particle.SCULK_SOUL, struck, 60, RADIUS / 2, 0.3, RADIUS / 2, 0.08));
        SkillModel.scatter(SkillLook.painted(her.getBukkitLivingEntity()), struck, new Vector(0, 1, 0), "shadow", "shard", 10, RADIUS, 1, 1.2f, 12);
        for (Player player : players) {
            if (Math.abs(player.getY() - place.getY()) <= 3 && StrixSection.away(player, place) <= RADIUS) her.hurt(player, "sentence", DEADLY, 0.3);
        }
        return true;
    }

    void close() {
        mark.close();
    }
}
