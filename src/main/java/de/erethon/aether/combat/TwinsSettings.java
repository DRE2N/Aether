package de.erethon.aether.combat;

/** What can be set for Iva and Oren, the Twice-Born. */
public final class TwinsSettings {

    public static final MobSettings SETTINGS = MobSettings.builder().multiplier().attacks()
            .attack("slash", "Oren: slash", 75, 32, "A wide sweep in front of him.")
            .attack("backhand", "Oren: backhand", 60, 13, "A wide sweep, often right after the slash.")
            .attack("slam", "Oren: slam", 120, 37, "A line. The splash at its end takes half of that.")
            .attack("thrust", "Oren: thrust", 85, 25, "He dashes forward.")
            .attack("wheel", "Oren: wheel", 50, 27, "Three times all around him, half a second apart.")
            .attack("flurry", "Iva: last blow of the flurry", 75, 42, "A line. The two sweeps before it take 45 % of that.")
            .attack("snip", "Iva: snip", 105, 30, "A wide line in front of her.")
            .attack("dash", "Iva: dash", 60, 21, "Whoever is in her way.")
            .attack("whirl", "Iva: whirl", 40, 20, "Three times all around her, half a second apart.")
            .attack("needles", "Iva: needles", 60, 22, "A cone that reaches far.")
            .attack("echo", "Echo of a blow", 50, 34, "The blows that the other one has made below the water, one after the other.")
            .attack("web", "Thread of her web", 35, 64, "If Iva is left. Six threads, one after the other.")
            .attack("wave", "Wave", 60, 26, "If Oren is left. The next ones come where the gaps were.")
            .build();

    private TwinsSettings() {
    }
}
