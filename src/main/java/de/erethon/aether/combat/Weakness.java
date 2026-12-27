package de.erethon.aether.combat;

import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;

import java.util.Locale;
import java.util.function.Supplier;

/** An element a creature takes more damage from. It raises every kind of damage of an attacker with that element. */
public enum Weakness {

    FIRE(() -> Attribute.ADVANTAGE_FIRE),
    WATER(() -> Attribute.ADVANTAGE_WATER),
    EARTH(() -> Attribute.ADVANTAGE_EARTH),
    AIR(() -> Attribute.ADVANTAGE_AIR);

    /** Element points for twice the damage, before the limit. */
    private static final double POINTS = 1000;
    private static final double MOST = 0.5;

    private final Supplier<Attribute> attribute;

    Weakness(Supplier<Attribute> attribute) {
        this.attribute = attribute;
    }

    public static Weakness byName(String name) {
        try {
            return name == null ? null : valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** What damage of the attacker is multiplied with. */
    public double factor(LivingEntity attacker) {
        var instance = attacker.getAttribute(attribute.get());
        return instance == null ? 1 : factor(instance.getValue());
    }

    static double factor(double points) {
        return 1 + Math.clamp(points / POINTS, 0, MOST);
    }
}
