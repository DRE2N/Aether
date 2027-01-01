package de.erethon.aether.combat;

import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What can be set in the file of a mob because of its class. This is the only place that knows the fields, their limits
 * and what they mean. A class that is registered in {@link MobSettingsRegistry} gets them in Hermes, where they are shown
 * and checked without any further code.
 */
public final class MobSettings {

    /** Where the file of a boss says what its attacks take, in percent of the full health of a player. */
    public static final String DAMAGE = "boss.damagePercent.";

    /** Where the file of a boss multiplies everything that it and its creatures take from players. */
    public static final String MULTIPLIER = "boss.damageMultiplierPercent";

    /** One value in the file of a mob. The path starts at the top of the file. */
    public sealed interface Field {

        @NotNull String path();

        /** What it is called in Hermes. */
        @NotNull String label();

        /** What it does, shown below the label. */
        @NotNull String description();

        /** What is wrong with this value, or null. */
        @Nullable String problem(@Nullable Object value);
    }

    /**
     * @param usual what is used if nothing is set
     * @param step  how far one click in Hermes changes it
     */
    public record NumberField(@NotNull String path, @NotNull String label, @NotNull String description, double usual, double min, double max, double step, boolean whole) implements Field {

        @Override
        public @Nullable String problem(@Nullable Object value) {
            if (!(value instanceof Number number) || whole && number.doubleValue() != Math.rint(number.doubleValue())) {
                return path + " must be " + (whole ? "a whole number." : "a number.");
            }
            return number.doubleValue() >= min && number.doubleValue() <= max ? null : path + " must be between " + text(min) + " and " + text(max) + ".";
        }

        private static String text(double value) {
            return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
        }
    }

    public record SwitchField(@NotNull String path, @NotNull String label, @NotNull String description, boolean usual) implements Field {

        @Override
        public @Nullable String problem(@Nullable Object value) {
            return value instanceof Boolean ? null : path + " must be true or false.";
        }
    }

    public record Choice(@NotNull String id, @NotNull String label) {
    }

    public record ChoiceField(@NotNull String path, @NotNull String label, @NotNull String description, @NotNull String usual, @NotNull List<Choice> choices) implements Field {

        @Override
        public @Nullable String problem(@Nullable Object value) {
            return find(value) != null ? null : path + " must be one of " + choices.stream().map(Choice::id).collect(Collectors.joining(", ")) + ".";
        }

        private @Nullable String find(@Nullable Object value) {
            return choices.stream().map(Choice::id).filter(id -> id.equalsIgnoreCase(String.valueOf(value))).findFirst().orElse(null);
        }
    }

    /**
     * Fields that Hermes shows together below a title.
     *
     * @param mobs the creatures they are about, if the mob calls others. Hermes links to them
     */
    public record Group(@NotNull String title, @NotNull List<String> mobs, @NotNull List<Field> fields) {
    }

    private final List<Group> groups;
    private final Map<String, Field> fields = new LinkedHashMap<>();

    private MobSettings(List<Group> groups) {
        this.groups = groups;
        for (Group group : groups) {
            for (Field field : group.fields()) {
                if (fields.put(field.path(), field) != null) throw new IllegalArgumentException(field.path() + " is there twice.");
            }
        }
    }

    public static @NotNull Builder builder() {
        return new Builder();
    }

    public @NotNull List<Group> groups() {
        return groups;
    }

    /** @param mob the configuration of a mob, or null for what is usual. This is the same for all that follow. */
    public double number(@Nullable ConfigurationSection mob, @NotNull String path) {
        NumberField field = field(path, NumberField.class);
        return mob == null ? field.usual() : Math.clamp(mob.getDouble(path, field.usual()), field.min(), field.max());
    }

    public int whole(@Nullable ConfigurationSection mob, @NotNull String path) {
        return (int) number(mob, path);
    }

    /** A field in seconds as ticks. */
    public int ticks(@Nullable ConfigurationSection mob, @NotNull String path) {
        return (int) Math.round(number(mob, path) * 20);
    }

    /** A field in percent as a share, so that 100 % are 1. */
    public double share(@Nullable ConfigurationSection mob, @NotNull String path) {
        return number(mob, path) / 100;
    }

    public boolean isOn(@Nullable ConfigurationSection mob, @NotNull String path) {
        SwitchField field = field(path, SwitchField.class);
        return mob == null ? field.usual() : mob.getBoolean(path, field.usual());
    }

    /** The id of what is chosen. */
    public @NotNull String choice(@Nullable ConfigurationSection mob, @NotNull String path) {
        ChoiceField field = field(path, ChoiceField.class);
        String chosen = mob == null ? null : field.find(mob.get(path));
        return chosen == null ? field.usual() : chosen;
    }

    /** What an attack takes, as a share of the full health of a player before armor. See {@link Builder#attack}. */
    public double damage(@Nullable ConfigurationSection mob, @NotNull String attack) {
        return share(mob, DAMAGE + attack);
    }

    /** What {@link Builder#multiplier} says, or 1 for a boss without it. */
    public double multiplier(@Nullable ConfigurationSection mob) {
        return has(MULTIPLIER) ? share(mob, MULTIPLIER) : 1;
    }

    /** What is set for a creature that it calls. The prefix is that of {@link Builder#helper}. */
    public @NotNull HelperStats helper(@Nullable ConfigurationSection mob, @NotNull String prefix) {
        String damage = helperPath(prefix, "damage");
        return new HelperStats(share(mob, helperPath(prefix, "health")), fields.containsKey(damage) ? share(mob, damage) : 0, share(mob, helperPath(prefix, "size")));
    }

    private static String helperPath(String prefix, String stat) {
        return prefix + (prefix.endsWith(".") ? stat : Character.toUpperCase(stat.charAt(0)) + stat.substring(1)) + "Percent";
    }

    public boolean has(@NotNull String path) {
        return fields.containsKey(path);
    }

    /** Everything that is set but makes no sense. */
    public @NotNull List<String> validate(@NotNull ConfigurationSection mob) {
        List<String> problems = new ArrayList<>();
        for (Field field : fields.values()) {
            String problem = mob.contains(field.path()) ? field.problem(mob.get(field.path())) : null;
            if (problem != null) problems.add(problem);
        }
        return problems;
    }

    private <T extends Field> T field(String path, Class<T> type) {
        if (!type.isInstance(fields.get(path))) throw new IllegalArgumentException("There is no " + type.getSimpleName() + " " + path + ".");
        return type.cast(fields.get(path));
    }

    /** Every field belongs to the group that was started last. */
    public static final class Builder {

        private final List<Group> groups = new ArrayList<>();

        private Builder() {
        }

        /** @param mobs the ids of the creatures it is about, if the mob calls others */
        public @NotNull Builder group(@NotNull String title, @NotNull String... mobs) {
            groups.add(new Group(title, List.of(mobs), new ArrayList<>()));
            return this;
        }

        /**
         * Health, damage and size of a creature that the mob calls. {@link MobSettings#helper} reads them.
         *
         * @param prefix of the paths: boss.brood.egg has boss.brood.eggHealthPercent, and boss.knights. has boss.knights.healthPercent
         * @param name   such as "an egg"
         * @param master such as "the Broodmother"
         * @param health what it usually can take, in percent of the health of its master
         * @param blow   what its blow usually takes, in percent of the health of a player. 0 if it never strikes
         */
        public @NotNull Builder helper(@NotNull String prefix, @NotNull String name, @NotNull String master, double health, double blow) {
            number(helperPath(prefix, "health"), "Health of " + name + " (%)", health, 0.01, 20, 0.1, "Share of the health of " + master + ".");
            if (blow > 0) {
                number(helperPath(prefix, "damage"), "Damage of " + name + " (%)", blow, 0, 500, 1, "What a blow takes, as a share of the full health of a player before armor.");
            }
            return size(helperPath(prefix, "size"), name);
        }

        /**
         * What an attack takes from whoever it hits. The code of a boss only says when and where it hits, see
         * {@link MobSettings#damage}.
         *
         * @param attack a move with strikes is called like its animation
         * @param usual  in percent of the full health of a player, before armor
         * @param ticks  how long before it lands players can see it coming, or 0 if it lasts
         * @param what   such as "A sweep in front of him."
         */
        public @NotNull Builder attack(@NotNull String attack, @NotNull String label, double usual, int ticks, @NotNull String what) {
            return number(DAMAGE + attack, label + " (%)", usual, 0, 500, 5, what + (ticks > 0 ? " Players see it coming for " + NumberField.text(ticks / 20.0) + " seconds." : ""));
        }

        /** One value for a quick change of a whole boss. What its attacks take belongs below {@link #attacks}. */
        public @NotNull Builder multiplier() {
            return group("Quick adjustment")
                    .multiplier(MULTIPLIER, "Damage of the whole boss (%)", "Multiplies all damage of the boss and of the creatures that it calls.");
        }

        /** The same for a part of a fight. It usually stays at 100 %. */
        public @NotNull Builder multiplier(@NotNull String path, @NotNull String label, @NotNull String what) {
            return number(path, label, 100, 0, 500, 5, what + " For quick changes. Leave it at 100 % once the damage of each attack fits.");
        }

        /** Begins the group for {@link #attack}. */
        public @NotNull Builder attacks() {
            return attacks("Damage of its attacks");
        }

        /** The same for a boss with so many that they need several groups. */
        public @NotNull Builder attacks(@NotNull String title) {
            return group(title + ", in % of the full health of a player before armor");
        }

        /** The size of a creature that the mob calls. */
        public @NotNull Builder size(@NotNull String path, @NotNull String name) {
            return number(path, "Size of " + name + " (%)", 100, 25, 300, 10, "Compared to the size in its own file.");
        }

        public @NotNull Builder number(@NotNull String path, @NotNull String label, double usual, double min, double max, double step, @NotNull String description) {
            return add(new NumberField(path, label, description, usual, min, max, step, false));
        }

        public @NotNull Builder whole(@NotNull String path, @NotNull String label, int usual, int min, int max, @NotNull String description) {
            return add(new NumberField(path, label, description, usual, min, max, 1, true));
        }

        public @NotNull Builder toggle(@NotNull String path, @NotNull String label, boolean usual, @NotNull String description) {
            return add(new SwitchField(path, label, description, usual));
        }

        public @NotNull Builder choice(@NotNull String path, @NotNull String label, @NotNull String usual, @NotNull String description, @NotNull Choice... choices) {
            return add(new ChoiceField(path, label, description, usual, List.copyOf(Arrays.asList(choices))));
        }

        private Builder add(Field field) {
            if (groups.isEmpty()) throw new IllegalStateException(field.path() + " needs a group.");
            if (field.label().isBlank() || field.description().isBlank()) throw new IllegalArgumentException(field.path() + " needs a label and a description.");
            Object usual = switch (field) {
                case NumberField number -> number.usual();
                case SwitchField toggle -> toggle.usual();
                case ChoiceField choice -> choice.usual();
            };
            if (field.problem(usual) != null) throw new IllegalArgumentException("The usual value does not fit: " + field.problem(usual));
            groups.getLast().fields().add(field);
            return this;
        }

        public @NotNull MobSettings build() {
            return new MobSettings(groups.stream().map(group -> new Group(group.title(), group.mobs(), List.copyOf(group.fields()))).toList());
        }
    }
}
