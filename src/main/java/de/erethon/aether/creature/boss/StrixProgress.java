package de.erethon.aether.creature.boss;

import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * How far a group has come with Strix, and what they have won. It outlives the boss: whoever loses against her goes on
 * where they were, although a dungeon then places a new one.
 */
final class StrixProgress {

    enum Step { TRIAL, GUARDIANS, FINALE }

    enum Verdict { OPEN, PASSED, LOST }

    /**
     * A gladiator that nobody has defeated.
     *
     * @param most what it could take when it was new, as a share of the health of Strix
     * @param left what it can still take
     */
    record Survivor(String creature, double most, double left) {
    }

    /** A new boss comes within seconds. Whoever needs longer than this has begun another run. */
    private static final long REMEMBERED_MILLIS = 60_000;

    private record Memory(StrixProgress progress, Set<UUID> group, long until) {
    }

    private static final Map<String, Memory> MEMORIES = new HashMap<>();

    private final Verdict[] verdicts = new Verdict[StrixHalls.COUNT];
    private final List<Survivor> survivors = new ArrayList<>();
    private int hall;
    private Step step = Step.TRIAL;
    private double wounds;
    /** What the running trial has already cost her. It is taken back if that begins again. */
    private double woundsNow;

    StrixProgress() {
        Arrays.fill(verdicts, Verdict.OPEN);
    }

    int hall() {
        return hall;
    }

    Step step() {
        return step;
    }

    /** Goes to a part of the fight. */
    void reach(int hall, @NotNull Step step) {
        this.hall = hall;
        this.step = step;
        woundsNow = 0;
        if (step != Step.TRIAL) return;
        verdicts[hall] = Verdict.OPEN;
        if (hall == StrixHalls.ARENA) survivors.clear();
    }

    /** The group has fallen. A trial that was not judged yet has never happened, not even if its time was already over. */
    void beginAgain() {
        woundsNow = 0;
        if (step == Step.TRIAL) survivors.clear();
    }

    /** What is left of her, as a share of her health. */
    double health() {
        return Math.max(0.1, 1 - wounds - woundsNow);
    }

    void wound(double share) {
        woundsNow += share;
    }

    /** The trial of this hall is over, and whatever it has cost her stays. */
    void judge(boolean passed) {
        verdicts[hall] = passed ? Verdict.PASSED : Verdict.LOST;
        wounds += woundsNow;
        woundsNow = 0;
    }

    boolean isPassed(int hall) {
        return verdicts[hall] == Verdict.PASSED;
    }

    boolean isLost(int hall) {
        return verdicts[hall] == Verdict.LOST;
    }

    List<Survivor> survivors() {
        return survivors;
    }

    /** For testing: as if all trials had ended like this. */
    static StrixProgress after(boolean passed, double perHall) {
        StrixProgress progress = new StrixProgress();
        for (int hall = 0; hall < StrixHalls.COUNT; hall++) {
            progress.reach(hall, Step.TRIAL);
            if (passed) progress.wound(perHall);
            progress.judge(passed);
        }
        return progress;
    }

    // -- Memory

    private static String key(Location library) {
        return library.getWorld().getUID() + " " + library.getBlockX() + " " + library.getBlockY() + " " + library.getBlockZ();
    }

    void remember(@NotNull Location library, @NotNull Collection<UUID> group) {
        MEMORIES.put(key(library), new Memory(this, new HashSet<>(group), System.currentTimeMillis() + REMEMBERED_MILLIS));
    }

    /**
     * What a group has reached at this place. It can only be asked for once.
     *
     * @return null if there is nothing to go on with, or if it belongs to others
     */
    static @Nullable StrixProgress recall(@NotNull Location library, @NotNull Collection<UUID> group) {
        MEMORIES.values().removeIf(memory -> memory.until < System.currentTimeMillis());
        Memory memory = MEMORIES.remove(key(library));
        if (memory == null || group.stream().noneMatch(memory.group::contains)) return null;
        memory.progress.beginAgain();
        return memory.progress;
    }

    static void forget(@NotNull Location library) {
        MEMORIES.remove(key(library));
    }
}
