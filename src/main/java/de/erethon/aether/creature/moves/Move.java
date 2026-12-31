package de.erethon.aether.creature.moves;

import de.erethon.aether.ai.behavior.AetherAction;
import de.erethon.aether.ai.behavior.AetherCondition;
import de.erethon.aether.ai.behavior.BehaviorLoader;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * One special attack of a mob from {@code ai.moves}: an animation together with a spell, actions, or both. All ticks count
 * from the beginning of the animation.
 *
 * @param spell             id of the spell that is cast at the beginning, or null
 * @param animation         of its model, or null
 * @param ticks             length of the animation
 * @param rest              at least that many ticks until the mob does the same again
 * @param isUrgent          whether it comes before all others and does not wait for them
 * @param actsAt            tick at which something happens to others, or {@link #BY_SPELL}
 * @param interruptibleUntil before this tick a blow can stop it, or {@link #BY_SPELL} for as long as the spell needs the mob
 * @param conditions        all of them have to be true
 * @param actions           what the mob does at {@code actsAt} besides the spell
 */
public record Move(@NotNull String id, @Nullable String spell, @Nullable String animation, int ticks, int rest, boolean isUrgent, @NotNull Interrupt interrupt,
                   int actsAt, int interruptibleUntil, @NotNull List<AetherCondition> conditions, @NotNull List<AetherAction> actions) {

    /** What it takes to stop a mob. A stun always does. */
    public enum Interrupt {
        NEVER(Double.POSITIVE_INFINITY), HEAVY(0.12), ANY(0);

        private final double share;

        Interrupt(double share) {
            this.share = share;
        }

        /** Whether losing this share of its health is enough. */
        boolean isEnough(double lost) {
            return lost >= share;
        }

        private static @Nullable Interrupt byName(String name) {
            for (Interrupt interrupt : values()) if (interrupt.name().equalsIgnoreCase(name)) return interrupt;
            return null;
        }
    }

    public static final int BY_SPELL = -1;

    public static final String PATH = "ai.moves";
    public static final String PAUSE = "ai.movePause";
    public static final String STAGGER = "ai.staggerTicks";
    public static final int USUAL_PAUSE = 50;
    public static final int USUAL_STAGGER = 20;
    private static final int LONGEST = 12000;

    /** @return everything that is wrong with the moves of a mob */
    public static @NotNull List<String> validate(@NotNull ConfigurationSection mob) {
        List<String> problems = new ArrayList<>();
        load(mob, problems::add);
        whole(mob, PAUSE, PAUSE, USUAL_PAUSE, 1, problems::add);
        whole(mob, STAGGER, STAGGER, USUAL_STAGGER, 1, problems::add);
        return problems;
    }

    /** Moves with a problem are left out. */
    public static @NotNull List<Move> load(@NotNull ConfigurationSection mob, @NotNull Consumer<String> problems) {
        ConfigurationSection section = mob.getConfigurationSection(PATH);
        if (section == null) {
            if (mob.contains(PATH)) problems.accept(PATH + " must contain moves by their names.");
            return List.of();
        }
        List<Move> moves = new ArrayList<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection move = section.getConfigurationSection(id);
            List<String> own = new ArrayList<>();
            if (move == null) own.add(PATH + "." + id + " is empty.");
            else {
                Move loaded = read(id, move, own::add);
                if (own.isEmpty()) moves.add(loaded);
            }
            own.forEach(problems);
        }
        return List.copyOf(moves);
    }

    private static Move read(String id, ConfigurationSection move, Consumer<String> problems) {
        String path = PATH + "." + id;
        String spell = move.getString("spell"), animation = move.getString("animation");
        List<AetherAction> actions = parse(move, "actions", path, BehaviorLoader::parseAction, problems);
        if (spell == null && move.getStringList("actions").isEmpty()) problems.accept(path + " needs a spell or actions.");
        if (!move.contains("ticks")) problems.accept(path + ".ticks is missing. It is the length of the animation.");
        int ticks = whole(move, "ticks", path + ".ticks", USUAL_STAGGER, 1, problems);
        if (spell == null && !move.contains("actsAt")) problems.accept(path + ".actsAt is missing. Without a spell nothing else tells when it acts.");
        int actsAt = whole(move, "actsAt", path + ".actsAt", BY_SPELL, 0, problems);
        if (actsAt >= ticks) problems.accept(path + ".actsAt must be before its end.");
        Interrupt interrupt = Interrupt.byName(move.getString("interrupt", "heavy"));
        if (interrupt == null) problems.accept(path + ".interrupt must be never, heavy or any.");
        return new Move(id, spell, animation, ticks, whole(move, "rest", path + ".rest", 0, 0, problems), move.getBoolean("urgent"), interrupt, actsAt,
                whole(move, "interruptibleUntil", path + ".interruptibleUntil", BY_SPELL, 0, problems),
                parse(move, "conditions", path, BehaviorLoader::parseCondition, problems), actions);
    }

    private static int whole(ConfigurationSection section, String key, String path, int usual, int min, Consumer<String> problems) {
        if (!section.contains(key)) return usual;
        if (section.get(key) instanceof Integer number && number >= min && number <= LONGEST) return number;
        problems.accept(path + " must be a whole number from " + min + " to " + LONGEST + ".");
        return usual;
    }

    private static <T> List<T> parse(ConfigurationSection move, String key, String path, Function<String, T> parser, Consumer<String> problems) {
        List<T> parsed = new ArrayList<>();
        for (String line : move.getStringList(key)) {
            if (BehaviorLoader.needsState(line)) {
                problems.accept(path + "." + key + ": " + line.split(";")[0].toLowerCase(Locale.ROOT) + " only works in the states of ai.behavior.");
                continue;
            }
            T result = null;
            try {
                result = parser.apply(line);
            } catch (IllegalArgumentException ignored) {
                // The same as an unknown one
            }
            if (result == null) problems.accept(path + "." + key + ": " + line + " is not known or incomplete.");
            else parsed.add(result);
        }
        return List.copyOf(parsed);
    }
}
