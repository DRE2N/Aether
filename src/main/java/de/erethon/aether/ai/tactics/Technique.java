package de.erethon.aether.ai.tactics;

import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;

/** A special attack that the mobs of a camp have in common. */
public enum Technique {

    /** Runs straight at the place where the opponent stood, and stumbles if it misses. */
    CHARGE(160, FightingStyle.BEAST, FightingStyle.RAIDER, FightingStyle.SOLDIER),
    /** Jumps at the opponent from a few blocks away. */
    POUNCE(120, FightingStyle.BEAST),
    /** Throws a net that slows down whoever it hits. */
    NET(220, FightingStyle.RAIDER),
    /** The leader makes the others furious, unless somebody hits it in time. */
    WAR_CRY(360, FightingStyle.BEAST, FightingStyle.RAIDER, FightingStyle.SOLDIER),
    /** Shields take half of the damage from the front. */
    SHIELDS(0, FightingStyle.SOLDIER),
    /** Hurt mobs get faster and stronger. */
    FRENZY(0, FightingStyle.MINDLESS);

    private final int pause;
    private final List<FightingStyle> styles;

    Technique(int pause, FightingStyle... styles) {
        this.pause = pause;
        this.styles = List.of(styles);
    }

    int pause() {
        return pause;
    }

    boolean fits(FightingStyle style) {
        return styles.contains(style);
    }

    public static Technique random(FightingStyle style, boolean hasLeader, RandomGenerator random) {
        List<Technique> possible = java.util.Arrays.stream(values()).filter(technique -> technique.fits(style) && (hasLeader || technique != WAR_CRY)).toList();
        return possible.get(random.nextInt(possible.size()));
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
