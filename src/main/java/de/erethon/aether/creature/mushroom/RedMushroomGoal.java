package de.erethon.aether.creature.mushroom;

import de.erethon.aether.creature.moves.KeepAwayGoal;
import de.erethon.papyrus.CraftPDamageType;
import de.erethon.spellbook.aoe.telegraph.Telegraph;
import de.erethon.spellbook.aoe.telegraph.TelegraphStyle;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Sound;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;

/** Everything a {@link RedMushroom} does with its poison. */
final class RedMushroomGoal extends MushroomGoal {

    private static final int PAUSE = 40;
    private static final int STAGGER_TICKS = 24;

    private static final double THROW_FROM = 3.5;
    private static final double THROW_HEIGHT = 6;
    /** Where the pod is when it leaves the hand: in front of it, to its right, above the ground. */
    private static final double HAND_AHEAD = 0.75;
    private static final double HAND_RIGHT = 0.25;
    private static final double HAND_HEIGHT = 0.75;

    private static final double PUFF_RADIUS = 2.4;
    private static final double PUFF_DAMAGE = 0.5;
    private static final double PUFF_KNOCKBACK = 0.7;
    private static final int PUFF_POISON_TICKS = 40;
    private static final double HOP = 0.42;
    private static final double HOP_HEIGHT = 0.28;
    private static final int LANDS_AT = 17;

    private Vec3 impact = Vec3.ZERO;
    private int flight;

    RedMushroomGoal(RedMushroom mob) {
        super(mob, PAUSE, MushroomMove.THROW, MushroomMove.PUFF);
    }

    @Override
    protected int staggerTicks() {
        return STAGGER_TICKS;
    }

    @Override
    protected boolean fits(MushroomMove candidate, LivingEntity target, double distance) {
        return switch (candidate) {
            case THROW -> distance > THROW_FROM && distance < KeepAwayGoal.FARTHEST + 2 && Math.abs(target.getY() - mob.getY()) < THROW_HEIGHT
                    && mob.ground(target.position()) != null;
            case PUFF -> distance < PUFF_RADIUS && Math.abs(target.getY() - mob.getY()) < 1.5;
            default -> false;
        };
    }

    @Override
    protected int warning(MushroomMove chosen, LivingEntity target) {
        return chosen == MushroomMove.THROW ? chosen.actsAt() + MushroomMove.flight(mob.distanceOnGround(target)) : chosen.actsAt();
    }

    @Override
    protected Telegraph begin(MushroomMove chosen, LivingEntity target) {
        if (chosen == MushroomMove.PUFF) {
            mob.sound(Sound.ENTITY_PUFFER_FISH_BLOW_UP, 1.2f, 0.7f);
            return Telegraph.circle(mob.getBukkitEntity().getLocation(), PUFF_RADIUS * mob.size()).style(TelegraphStyle.BLOOD).by(mob.getBukkitLivingEntity())
                    .charge(chosen.actsAt()).show();
        }
        Vec3 below = mob.ground(target.position());
        impact = below == null ? target.position() : below;
        flight = MushroomMove.flight(mob.distanceOnGround(target));
        mob.sound(Sound.BLOCK_FUNGUS_PLACE, 1.4f, 0.6f);
        return Telegraph.circle(mob.location(impact), SporePod.RADIUS).style(TelegraphStyle.BLOOD).by(mob.getBukkitLivingEntity()).charge(chosen.actsAt() + flight).show();
    }

    @Override
    protected void act(MushroomMove current, int tick, @Nullable LivingEntity target, @Nullable Telegraph area) {
        if (current == MushroomMove.PUFF) {
            puff(tick);
            return;
        }
        if (target != null && tick < MushroomMove.THROW.actsAt()) mob.turnTo(target);
        if (target != null && tick < MushroomMove.THROW_AIMS_UNTIL) {
            Vec3 below = mob.ground(target.position());
            if (below != null) {
                impact = below;
                if (area != null) area.move(mob.location(below));
            }
        }
        if (tick != MushroomMove.THROW.actsAt()) return;
        mob.sound(Sound.ENTITY_SNOWBALL_THROW, 1.2f, 0.6f);
        SporePod.fly(mob, hand(), impact, flight, area);
        releaseArea();
    }

    private Vec3 hand() {
        Vector ahead = mob.facing();
        double size = mob.size();
        return mob.position().add((ahead.getX() * HAND_AHEAD - ahead.getZ() * HAND_RIGHT) * size, HAND_HEIGHT * size, (ahead.getZ() * HAND_AHEAD + ahead.getX() * HAND_RIGHT) * size);
    }

    private void puff(int tick) {
        if (tick == LANDS_AT) mob.setDeltaMovement(0, mob.getDeltaMovement().y, 0);
        if (tick != MushroomMove.PUFF.actsAt()) return;
        mob.sound(Sound.ENTITY_PUFFER_FISH_BLOW_OUT, 1.4f, 0.6f);
        mob.sound(Sound.BLOCK_FUNGUS_BREAK, 1.2f, 0.7f);
        Vec3 middle = mob.position();
        SporeCloud.dust(mob.location(middle.add(0, 0.8 * mob.size(), 0)), 60, PUFF_RADIUS * mob.size() * 0.4, 0.4);
        for (LivingEntity victim : mob.enemies(middle, PUFF_RADIUS * mob.size(), 1.8)) {
            if (mob.hurt(victim, PUFF_DAMAGE, CraftPDamageType.MAGIC, PUFF_KNOCKBACK)) SporeCloud.poison(mob, victim, PUFF_POISON_TICKS);
        }
        Vector back = mob.facing().multiply(-HOP);
        mob.setDeltaMovement(back.getX(), HOP_HEIGHT, back.getZ());
        mob.setOnGround(false);
        mob.needsSync = true;
    }

    @Override
    protected void breakOff(MushroomMove current) {
    }
}
