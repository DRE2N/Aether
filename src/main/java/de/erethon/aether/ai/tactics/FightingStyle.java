package de.erethon.aether.ai.tactics;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Set;

/** How a kind of mob behaves in a group. */
public enum FightingStyle {

    /** Surrounds its prey and pounces, but scatters without the leader of the pack. */
    BEAST(3),
    /** Flanks, baits and throws things. The last one may run for help. */
    RAIDER(2),
    /** Holds a line, protects its archers and gets furious if the leader falls. */
    SOLDIER(2),
    /** Comes straight at its opponent, all at once, and never retreats. */
    MINDLESS(Integer.MAX_VALUE);

    private static final Set<EntityType<?>> UNDEAD = Set.of(EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.DROWNED, EntityTypes.ZOMBIE_VILLAGER,
            EntityTypes.SKELETON, EntityTypes.STRAY, EntityTypes.BOGGED, EntityTypes.WITHER_SKELETON, EntityTypes.ZOMBIFIED_PIGLIN);
    private static final Set<EntityType<?>> PEOPLE = Set.of(EntityTypes.PLAYER, EntityTypes.MANNEQUIN, EntityTypes.PIGLIN, EntityTypes.PIGLIN_BRUTE,
            EntityTypes.PILLAGER, EntityTypes.VINDICATOR, EntityTypes.EVOKER, EntityTypes.ILLUSIONER, EntityTypes.WITCH, EntityTypes.VILLAGER);

    /** How many attack the same opponent at once, while the others wait for an opening. */
    private final int attackers;

    FightingStyle(int attackers) {
        this.attackers = attackers;
    }

    public int attackers() {
        return attackers;
    }

    public boolean speaks() {
        return this == RAIDER || this == SOLDIER;
    }

    public static @Nullable FightingStyle byName(@Nullable String name) {
        if (name == null) return null;
        for (FightingStyle style : values()) {
            if (style.name().equalsIgnoreCase(name)) return style;
        }
        return null;
    }

    public static FightingStyle of(AetherBaseMob mob) {
        NPCData data = mob.getData();
        if (data.getFightingStyle() != null) return data.getFightingStyle();
        if (UNDEAD.contains(data.getDisplayType())) return MINDLESS;
        if (!PEOPLE.contains(data.getDisplayType())) return BEAST;
        return mob.getOffhandItem().is(Items.SHIELD) ? SOLDIER : RAIDER;
    }

    /** Whether the kind of mob has hands to throw something with. */
    public static boolean hasHands(EntityType<?> type) {
        return UNDEAD.contains(type) || PEOPLE.contains(type);
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
