package de.erethon.aether.creature.hellhound;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** One of the hounds of a pack, told apart by its model. All distances are in blocks for a model of the normal size. */
enum HellhoundKind {

    /** Leads the pack. */
    GAUNT("hellhound_gaunt", 3.2, 2.6, HellhoundMove.POUNCE, HellhoundMove.HOWL),
    /** Small and fast. */
    ASH_WOLF("hellhound_ashwolf", 3.2, 2.7, HellhoundMove.POUNCE),
    /** Slow and heavy. */
    BRUTE("hellhound_brute", 4.1, 3.5, HellhoundMove.POUNCE, HellhoundMove.BREATH);

    private final String model;
    private final double reach;
    private final double mouth;
    private final List<HellhoundMove> moves;

    HellhoundKind(String model, double reach, double mouth, HellhoundMove... moves) {
        this.model = model;
        this.reach = reach;
        this.mouth = mouth;
        this.moves = List.of(moves);
    }

    static HellhoundKind of(@Nullable String model) {
        for (HellhoundKind kind : values()) if (kind.model.equalsIgnoreCase(model)) return kind;
        return GAUNT;
    }

    String model() {
        return model;
    }

    /** From its middle to the farthest place where it bites. */
    double reach() {
        return reach;
    }

    /** From its middle to its mouth. */
    double mouth() {
        return mouth;
    }

    List<HellhoundMove> moves() {
        return moves;
    }
}
