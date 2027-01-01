package de.erethon.aether.creature.boss;

import de.erethon.spellbook.spells.vfx.ModelProp;
import de.erethon.spellbook.spells.vfx.PlainParticles;
import de.erethon.spellbook.spells.vfx.SkillLook;
import de.erethon.spellbook.spells.vfx.SkillModel;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * The books of the {@link StrixDictation} while they change places. A book is a part of its desk, so for that time each
 * desk hides its own, and a second model of which only the book is left takes off in its place.
 */
final class StrixDictationBooks {

    private static final String BOOK = "book";
    /** Until everybody sees the second models, both are there. They are in the same place. */
    static final int SETTLES = 3;
    private static final double HIGH = 5;
    private static final double ASIDE = 2.6;
    /** They are larger in the air, so that they can be followed from the other side of the hall. */
    private static final double GROWS = 0.6;
    /** The book lies that high on its desk, at the size of the desk. */
    private static final double BOOK_UP = 1.75;
    private static final int TRAIL = 3;
    private static final int TRAIL_TICKS = 12;
    private static final double SEEN_FROM = 48;

    private static final class Flight {
        private final ModelProp book;
        private final Location from;
        private final Location to;
        private int age;

        private Flight(ModelProp book, Location from, Location to) {
            this.book = book;
            this.from = from;
            this.to = to;
        }
    }

    private final LivingEntity her;
    private final List<@Nullable ModelProp> desks;
    private final List<ModelProp> books = new ArrayList<>();
    private final List<Flight> flights = new ArrayList<>();
    private final double size;
    private final int ticks;
    private int settles;

    /**
     * @param desks the models of the desks in their order
     * @param size  of a desk
     * @param ticks that a book is in the air
     */
    StrixDictationBooks(@NotNull LivingEntity her, @NotNull List<@Nullable ModelProp> desks, double size, int ticks) {
        this.her = her;
        this.desks = desks;
        this.size = size;
        this.ticks = ticks;
    }

    /** @param models shows another desk at the same place */
    void take(@NotNull Function<Location, @Nullable ModelProp> models) {
        for (ModelProp desk : desks) {
            ModelProp book = desk == null ? null : models.apply(desk.place());
            books.add(book);
            if (book == null) continue;
            book.pose("open");
            book.showOnly(BOOK);
        }
        settles = SETTLES;
    }

    /** The books of two desks change places. */
    void swap(int first, int second) {
        if (books.isEmpty()) return;
        ModelProp one = books.get(first), other = books.get(second);
        if (one == null || other == null) return;
        flights.add(new Flight(one, one.place(), other.place()));
        flights.add(new Flight(other, other.place(), one.place()));
        books.set(first, other);
        books.set(second, one);
    }

    /** Where the book is that belongs to a desk from now on, or null if there is none. */
    @Nullable Location place(int desk) {
        ModelProp book = books.isEmpty() ? null : books.get(desk);
        return book == null ? null : book.place();
    }

    /** To be called every tick. */
    void tick() {
        if (settles > 0 && --settles == 0) for (ModelProp desk : desks) if (desk != null) desk.hide(BOOK);
        flights.removeIf(flight -> {
            Location before = flight.book.place();
            double share = (double) ++flight.age / ticks;
            flight.book.move(StrixDictationPlan.flight(flight.from, flight.to, share, HIGH, ASIDE));
            flight.book.resize(size * (1 + GROWS * Math.sin(Math.PI * share)));
            trail(before, flight.book.place());
            return flight.age >= ticks;
        });
    }

    /** Tells the eye which way they have come. */
    private void trail(Location from, Location to) {
        Location start = from.clone().add(0, BOOK_UP, 0);
        Vector way = to.toVector().subtract(from.toVector());
        PlainParticles.show(her, start, SEEN_FROM, viewer -> {
            for (int i = 1; i <= TRAIL; i++) {
                viewer.spawnParticle(Particle.END_ROD, start.clone().add(way.clone().multiply((double) i / TRAIL)), 2, 0.15, 0.15, 0.15, 0.005, null, true);
            }
        });
        SkillModel.flash(SkillLook.painted(her), start, start.toVector().add(way), "hierophant", "beam_glow", 0.5f, TRAIL_TICKS);
    }

    /** All desks have their own book again. It looks like the one that has landed there. */
    void putBack() {
        flights.clear();
        settles = 0;
        for (ModelProp desk : desks) if (desk != null) desk.show(BOOK);
    }

    /** Takes the second models away. Better a moment after {@link #putBack}, or there is no book in between. */
    void remove() {
        books.stream().filter(Objects::nonNull).forEach(ModelProp::remove);
        books.clear();
    }
}
