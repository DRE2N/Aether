package de.erethon.aether.creature.boss;

import de.erethon.aether.creature.NPCData;
import de.erethon.spellbook.spells.vfx.BlockBurst;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;

/** An egg of the Broodmother. Its shell shows how far it is: dull, then glowing, and at last something knocks from inside. */
public class BroodEgg extends FixedMob {

    private static final int RISE_TICKS = 12;
    private static final int KNOCK_GAP = 14;

    private int age;
    private int stage;

    protected BroodEgg(EntityType<? extends Mob> type, Level world) {
        super(type, world);
    }

    public BroodEgg(NPCData data, World world) {
        this(data, world, null);
    }

    public BroodEgg(NPCData data, World world, Integer overrideLevel) {
        super(data, world, overrideLevel);
    }

    /** So that whoever looks elsewhere hears that there is a new one. */
    void appear() {
        Location place = getBukkitEntity().getLocation();
        play(Sound.ENTITY_SLIME_SQUISH, 0.5f);
        slime(getBukkitLivingEntity(), place.add(0, 0.5, 0), 20, 0.5, 0.3);
    }

    /**
     * To be called every tick in which it ripens.
     *
     * @return whether it is ripe. Then it waits until somebody lets it hatch.
     */
    boolean ripen(int ripe) {
        if (age < ripe) age++;
        int next = BroodMoves.ripeness(age, ripe);
        if (next != stage && age > RISE_TICKS) {
            stage = next;
            getModel().getAnimationComponent().playAnimation("ripen_" + stage, false, 4);
        }
        if (stage == 3 && tickCount % KNOCK_GAP == 0) play(Sound.ENTITY_TURTLE_EGG_CRACK, 0.6f);
        return age >= ripe;
    }

    boolean isKnocking() {
        return stage == 3;
    }

    /** @return ticks until it hatches */
    int left(int ripe) {
        return ripe - age;
    }

    /** It bursts, without having been killed by anybody. */
    void burst() {
        Location place = getBukkitEntity().getLocation();
        play(Sound.ENTITY_TURTLE_EGG_BREAK, 0.6f);
        play(Sound.BLOCK_HONEY_BLOCK_BREAK, 0.7f);
        slime(getBukkitLivingEntity(), place.add(0, 1, 0), 30, 0.5, 0.5);
        getModel().removeWithDeathAnimation();
        remove(RemovalReason.KILLED);
    }

    static void slime(LivingEntity source, Location place, int count, double wide, double high) {
        PlainParticles.show(source, place, viewer -> viewer.spawnParticle(Particle.ITEM_SLIME, place, count, wide, high, wide, 0.1));
        BlockBurst.pieces(source, place, Material.SLIME_BLOCK, 2 * count, wide, high);
    }

    private void play(Sound sound, float pitch) {
        getBukkitEntity().getWorld().playSound(getBukkitEntity().getLocation(), sound, SoundCategory.HOSTILE, 1.6f, pitch);
    }
}
