package de.erethon.aether.creature.orc;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** One of the orcs of a tribe, told apart by its model. All distances are in blocks for a model of the normal size. */
enum OrcKind {

    /** Fast, with an axe in each hand. He hits hard but does not last long. */
    BERSERKER("orc_berserker", 2.4, 27, OrcMove.LEAP),
    /** Slow, with a tree trunk. */
    CLUB("orc_club", 2.8, 26, OrcMove.SLAM),
    /** Holds the front with a shield. */
    SHIELD("orc_shield", 2.6, 24, OrcMove.BASH),
    CHIEF("orc_chief", 2.8, 28, OrcMove.CALL),
    /** Stays behind the others. */
    SHAMAN("orc_shaman", 2.4, 24, OrcMove.SPIRIT, OrcMove.MEND, OrcMove.SHOVE);

    private final String model;
    private final double reach;
    private final int blowTicks;
    private final List<OrcMove> moves;

    OrcKind(String model, double reach, int blowTicks, OrcMove... moves) {
        this.model = model;
        this.reach = reach;
        this.blowTicks = blowTicks;
        this.moves = List.of(moves);
    }

    static OrcKind of(@Nullable String model) {
        for (OrcKind kind : values()) if (kind.model.equalsIgnoreCase(model)) return kind;
        return SHIELD;
    }

    String model() {
        return model;
    }

    /** From his middle to the farthest place where his weapon hits. */
    double reach() {
        return reach;
    }

    /** Length of an ordinary blow. */
    int blowTicks() {
        return blowTicks;
    }

    List<OrcMove> moves() {
        return moves;
    }
}
