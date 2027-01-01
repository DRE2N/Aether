package de.erethon.aether.creature;

import de.erethon.aether.Aether;
import de.erethon.aether.ai.behavior.BehaviorDefinition;
import de.erethon.aether.ai.behavior.BehaviorLoader;
import de.erethon.aether.ai.GoalLoader;
import de.erethon.aether.ai.goals.AEPathfinderGoal;
import de.erethon.aether.qxl.AetherScript;
import de.erethon.aether.ai.goals.KeepAwayGoal;
import de.erethon.aether.ai.goals.MeleeAttackGoal;
import de.erethon.aether.ai.goals.RangedBowAttackGoal;
import de.erethon.aether.ai.goals.RangedCrossbowAttackGoal;
import de.erethon.aether.ai.tactics.FightingStyle;
import de.erethon.aether.combat.MobAttributeRange;
import de.erethon.aether.combat.MobLevelInfo;
import de.erethon.aether.combat.MobLevelLoot;
import de.erethon.aether.combat.Weakness;
import de.erethon.aether.combat.MobLootEntry;
import de.erethon.aether.combat.MobXPRange;
import de.erethon.aether.combat.SpellCastEntry;
import de.erethon.aether.creature.moves.Move;
import de.erethon.hephaestus.items.HItem;
import de.erethon.hephaestus.items.HItemLibrary;
import de.erethon.hephaestus.utils.HRandom;
import de.erethon.spellbook.api.SpellLibrary;
import net.kyori.adventure.text.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attributable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.craftbukkit.attribute.CraftAttribute;
import org.bukkit.craftbukkit.entity.CraftEntityType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

public class NPCData implements Cloneable {

    public static final int MIN_CHASE_DISTANCE = 8;
    public static final int MAX_CHASE_DISTANCE = 64;

    private static final Aether plugin = Aether.getInstance();

    // General
    private String ID;
    private int currentVersion = 0;
    private boolean isValid = false;
    ConfigurationSection cfg;
    private Class entityClass;
    private EntityType displayType;
    private MobCategory mobCategoryOverride;
    private Component displayName = Component.text("NPC");
    private boolean instancable = false;
    private boolean hasCollision = true;
    private boolean persistent = false;
    private boolean invulnerable;
    private boolean invulnerableToPlayers = false;
    private boolean glowing;
    private boolean gravity = true;
    private boolean nameTagVisible;
    private int noDamageTicks;
    private int maximumAir;

    private String modelID = "";

    // Players
    private String skinLink = "https://minesk.in/c39b10d504e0453788d0c81ec9ab970e";
    private List<String> skins = new ArrayList<>();
    private int skinLayers = 127;
    Random random = new Random();

    // Attributes
    private final Map<Holder<Attribute>, Double> attributes = new HashMap<>();
    private final Map<Holder<Attribute>, Double> configuredAttributes = new HashMap<>();

    // Equipment
    private HItem mainHand;
    private HItem offHand;
    private HItem helmet;
    private HItem chest;
    private HItem leggings;
    private HItem boots;

    // Sounds & Messages
    private Sound attackSound;
    private Sound hurtSound = null;
    private Sound ambientSound = null;
    private Sound shootSound = null;
    private Sound deathSound = null;
    private List<String> ambientMessages = new ArrayList<>();
    private boolean randomTalker = false;

    // Combat
    String faction = null;
    EntityType projectile;
    BoundingBox hitbox;
    private BlockPos homeLocation = null;
    private int homeRange = -1;

    private final Set<SpellCastEntry> onDamagedSpells = new HashSet<>();
    private final Set<SpellCastEntry> onTimerSpells = new HashSet<>();
    private final Set<SpellCastEntry> onAttackSpells = new HashSet<>();
    private final Set<SpellCastEntry> onDeathSpells = new HashSet<>();
    private final Set<SpellCastEntry> onTargetSpells = new HashSet<>();

    // QXL
    private ConfigurationSection qxlSection;
    private @Nullable AetherScript script;

    // AI
    private Set<AEPathfinderGoal> goals = new HashSet<>();
    private Set<AEPathfinderGoal> targets = new HashSet<>();
    private @Nullable Boolean hostile;
    private @Nullable Boolean ranged;
    private boolean goalsConfigured;
    private boolean targetsConfigured;
    private List<Move> moves = List.of();
    private BehaviorDefinition behaviorDefinition;
    private final Map<String, GoalProfile> behaviorGoalProfiles = new HashMap<>();

    // Loot
    private int dropXP = 0;
    private Map<HItem, Float> loot = new HashMap<>();

    // Level System
    private Integer fixedLevel;
    private Map<Integer, Integer> levelWeights = new HashMap<>();
    private Map<Integer, MobLevelInfo> levelInfo = new HashMap<>();

    public NPCData(EntityType<?> displayType) {
        this.displayType = displayType;
    }

    public NPCData(ConfigurationSection cfg, String id) {
        this.cfg = cfg;
        this.ID = id;
        load();
    }

    public AetherBaseMob spawn(Location location) {
        return new AetherBaseMob(this, location.getWorld());
    }

    public Class<? extends AetherBaseMob> getEntityClass() {
        return entityClass;
    }

    public @NotNull EntityType<?> getDisplayType() {
        return displayType;
    }

    public MobCategory getMobCategoryOverride() {
        return mobCategoryOverride;
    }

    public Component getDisplayName() {
        return displayName;
    }

    public boolean isInstancable() {
        return instancable;
    }

    public int getCurrentVersion() {
        return currentVersion;
    }

    private boolean bossBreakbarEnabled;
    private FightingStyle fightingStyle;
    private Integer chaseDistance;

    /** Whether its camp follows it, see {@link #leadsCamp}. */
    public static final String LEADER = "ai.leader";

    /** Whether it always is the leader of its camp, so that no other one is chosen at random. */
    public boolean leadsCamp() {
        return cfg != null && cfg.getBoolean(LEADER);
    }

    public String getRank() {
        return cfg == null ? null : cfg.getString("rank", null);
    }

    /** How it fights together with others, or null if that follows from what it looks like. */
    public FightingStyle getFightingStyle() {
        return fightingStyle;
    }

    /** How far from its home it fights without conditions, or null for the usual distance. */
    public Integer getChaseDistance() {
        return chaseDistance;
    }

    /** The element this creature is weak to, or null. */
    public Weakness getWeakness() {
        return cfg == null ? null : Weakness.byName(cfg.getString("weakness"));
    }

    public boolean hasBossBreakbar() {
        return bossBreakbarEnabled;
    }

    public double getBossBreakbarMax() { return cfg.getDouble("boss.breakbar.max", 100.0); }
    public boolean isBossBreakbarAutoWindow() { return cfg.getBoolean("boss.breakbar.autoWindow", true); }
    public int getBossBreakbarWindowTicks() { return cfg.getInt("boss.breakbar.windowTicks", 140); }
    public int getBossBreakbarIntervalTicks() { return cfg.getInt("boss.breakbar.intervalTicks", 280); }
    public int getBossBreakbarBrokenTicks() { return cfg.getInt("boss.breakbar.brokenTicks", 120); }
    public double getBossBreakbarDamageMultiplier() { return cfg.getDouble("boss.breakbar.damageMultiplier", 1.5); }
    public double getBossBreakbarViewRadius() { return cfg.getDouble("boss.breakbar.viewRadius", 32.0); }
    public double getBossBreakbarCcPressurePerSecond() { return cfg.getDouble("boss.breakbar.ccPressurePerSecond", de.erethon.aether.combat.BreakbarSettings.DEFAULT_CC_PRESSURE_PER_SECOND); }

    public boolean isValid() {
        return isValid;
    }

    public String getID() {
        return ID;
    }

    public ConfigurationSection getCfg() {
        return cfg;
    }

    /**
     * The same creature with other {@link de.erethon.aether.combat.MobSettings}, for example in a dungeon. Only its class reads
     * them, when a mob is made. Everything else stays as it is in the file.
     *
     * @param settings values by their path in the file
     */
    public @NotNull NPCData with(@NotNull Map<String, ?> settings) {
        if (settings.isEmpty()) return this;
        try {
            NPCData copy = (NPCData) clone();
            copy.cfg = new MemoryConfiguration();
            cfg.getValues(true).forEach((path, value) -> {
                if (!(value instanceof ConfigurationSection)) copy.cfg.set(path, value);
            });
            settings.forEach(copy.cfg::set);
            return copy;
        } catch (CloneNotSupportedException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public BoundingBox getHitbox() {
        return hitbox;
    }

    public double getAttribute(Holder<Attribute> attribute) {
        return attributes.getOrDefault(attribute, 0.0);
    }

    public Map<Holder<Attribute>, Double> getAttributes() {
        return attributes;
    }

    public double getConfiguredAttribute(Holder<Attribute> attribute) {
        return configuredAttributes.getOrDefault(attribute, 0.0);
    }

    public boolean usesAttributeCurves(boolean hasSpawnLevel, Set<Holder<Attribute>> curvedAttributes) {
        if (cfg == null) {
            return false;
        }
        if (cfg.isBoolean("useAttributeCurves")) {
            return cfg.getBoolean("useAttributeCurves");
        }
        return hasSpawnLevel || hasLevels() || configuredAttributes.keySet().stream().anyMatch(curvedAttributes::contains);
    }

    public HItem getMainHand() {
        return mainHand;
    }

    public HItem getOffHand() {
        return offHand;
    }

    public HItem getHelmet() {
        return helmet;
    }

    public HItem getChest() {
        return chest;
    }

    public HItem getLeggings() {
        return leggings;
    }

    public HItem getBoots() {
        return boots;
    }

    public EntityType getProjectile() {
        return projectile;
    }


    public String getFaction() {
        return faction;
    }

    public Sound getAttackSound() {
        return attackSound;
    }

    public Sound getAmbientSound() {
        return ambientSound;
    }

    public Sound getShootSound() {
        return shootSound;
    }

    public Sound getDeathSound() {
        return deathSound;
    }

    public Sound getHurtSound() {
        return hurtSound;
    }

    public int getDropXP() {
        return dropXP;
    }

    public Map<HItem, Float> getLoot() {
        return loot;
    }

    public boolean hasCollision() {
        return hasCollision;
    }

    public boolean isPersistent() {
        return persistent;
    }

    public boolean isInvulnerable() {
        return invulnerable;
    }

    public boolean isInvulnerableToPlayers() {
        return invulnerableToPlayers;
    }

    public boolean isGlowing() {
        return glowing;
    }

    public boolean isGravity() {
        return gravity;
    }

    public boolean isNameTagVisible() {
        return nameTagVisible;
    }

    public int getNoDamageTicks() {
        return noDamageTicks;
    }

    public int getMaximumAir() {
        return maximumAir;
    }

    public String getSkinLink() {
        if (skins.isEmpty()) {
            return skinLink;
        }
        int index = random.nextInt(0, skins.size());
        return skins.get(index);
    }

    /** Whether it attacks on its own. Mobs ask for this in every tick, so it is only worked out once. */
    public boolean isHostile() {
        if (hostile == null) {
            hostile = mobCategoryOverride == MobCategory.MONSTER && !invulnerable
                    && ((!goalsConfigured && !targetsConfigured) || isRanged() || goals.stream().anyMatch(MeleeAttackGoal.class::isInstance));
        }
        return hostile;
    }

    public boolean isRanged() {
        if (ranged == null) {
            ranged = keepsAway() || goals.stream().anyMatch(goal -> goal instanceof RangedBowAttackGoal || goal instanceof RangedCrossbowAttackGoal);
        }
        return ranged;
    }

    /** Whether it fights from behind with something else than a bow. */
    public boolean keepsAway() {
        return goals.stream().anyMatch(KeepAwayGoal.class::isInstance);
    }

    /** Its special attacks. */
    public List<Move> getMoves() {
        return moves;
    }

    public Set<AEPathfinderGoal> getGoals() {
        return goals;
    }

    public Set<AEPathfinderGoal> getTargets() {
        return targets;
    }

    public boolean hasConfiguredGoals() {
        return goalsConfigured;
    }

    public boolean hasConfiguredTargets() {
        return targetsConfigured;
    }

    public BehaviorDefinition getBehaviorDefinition() {
        return behaviorDefinition;
    }

    public GoalProfile getBehaviorGoalProfile(String profileId) {
        return behaviorGoalProfiles.get(profileId);
    }

    public Map<String, GoalProfile> getBehaviorGoalProfiles() {
        return behaviorGoalProfiles;
    }

    public Set<SpellCastEntry> getOnDamagedSpells() {
        return onDamagedSpells;
    }

    public Set<SpellCastEntry> getOnTimerSpells() {
        return onTimerSpells;
    }

    public Set<SpellCastEntry> getOnAttackSpells() {
        return onAttackSpells;
    }

    public Set<SpellCastEntry> getOnDeathSpells() {
        return onDeathSpells;
    }

    public Set<SpellCastEntry> getOnTargetSpells() {
        return onTargetSpells;
    }

    public BlockPos getHomeLocation() {
        return homeLocation;
    }

    public int getHomeRange() {
        return homeRange;
    }

    public ConfigurationSection getQXLSection() {
        return qxlSection;
    }

    /** What its mobs do for quests, or null if it has nothing like that. Read again after a reload of QuestsXL. */
    public @Nullable AetherScript getScript() {
        if (qxlSection != null && (script == null || !script.isCurrent())) script = new AetherScript(getID(), qxlSection);
        return script;
    }

    private Sound loadSound(String name) {
        String key = cfg.getString("interaction.sounds." + name);
        if (key == null || key.isBlank()) {
            return null;
        }
        NamespacedKey soundKey = NamespacedKey.fromString(key);
        Sound sound = soundKey == null ? null : org.bukkit.Registry.SOUND_EVENT.get(soundKey);
        if (sound == null) {
            Aether.addException(ID, "Could not find " + name + " sound " + key, "Ensure the sound exists in the server", null);
        }
        return sound;
    }

    public void load() {
        bossBreakbarEnabled = cfg.getBoolean("boss.breakbar.enabled", false);
        fightingStyle = FightingStyle.byName(cfg.getString("fightingStyle"));
        if (cfg.contains("fightingStyle") && fightingStyle == null) {
            Aether.addException(ID, "Unknown fighting style " + cfg.getString("fightingStyle"), "Use beast, raider, soldier or mindless", null);
        }
        chaseDistance = cfg.isInt("chaseDistance") ? (Integer) Math.clamp(cfg.getInt("chaseDistance"), MIN_CHASE_DISTANCE, MAX_CHASE_DISTANCE) : null;
        Aether.getInstance().getLogger().fine("Loading npc " + ID);
        // Loading
        String classString = cfg.getString("class", "de.erethon.aether.creature.AetherBaseMob");
        try {
            Map.Entry<Plugin, Class<? extends Entity >> entry = Map.entry(plugin, (Class<? extends Entity>) Class.forName(classString));
            EntityType.customEntities.put(ID, entry);
            entityClass = entry.getValue();
        } catch (ClassNotFoundException e) {
            Aether.addException(ID, "Could not find class " + classString, "Ensure the class exists", null);
            return;
        }
        // General
        String displayTypeString = cfg.getString("displayType", "pig");
        Optional<Holder.Reference<EntityType<?>>> optional = BuiltInRegistries.ENTITY_TYPE.get(Identifier.fromNamespaceAndPath("minecraft", displayTypeString));
        if (optional.isEmpty()) {
            Aether.addException(ID, "Could not find displayType " + displayTypeString, "Ensure the displayType exists in vanilla", null);
            return;
        }
        displayType = optional.get().value();
        if (displayType == net.minecraft.world.entity.EntityTypes.PLAYER) {
            displayType = net.minecraft.world.entity.EntityTypes.MANNEQUIN; // Legacy support
        }
        String category = cfg.getString("mobCategory", "MONSTER");
        try {
            mobCategoryOverride = MobCategory.valueOf(category.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            // A typo would otherwise cost the mob the rest of its file
            mobCategoryOverride = MobCategory.MONSTER;
            Aether.addException(ID, "Unknown mobCategory " + category, "Use one of: " + String.join(", ", java.util.Arrays.stream(MobCategory.values()).map(Enum::name).toList()), null);
        }
        // Localized names
        displayName = Component.translatable("aether.entity." + getID().toLowerCase() + ".name");
        if (cfg.getConfigurationSection("name") != null) {
            if (cfg.contains("name.de")) {
                plugin.registerTranslation("aether.entity." + getID().toLowerCase() + ".name", Locale.GERMANY, cfg.getString("name.de"));
            }
            if (cfg.contains("name.en")) {
                plugin.registerTranslation("aether.entity." + getID().toLowerCase() + ".name", Locale.US, cfg.getString("name.en"));
            }
        }
        currentVersion = cfg.getInt("version", 0);
        instancable = cfg.getBoolean("instancable", false);
        modelID = cfg.getString("model", "");
        hasCollision = cfg.getBoolean("config.collision", true);
        persistent = cfg.getBoolean("config.persistent", false);
        invulnerable = cfg.getBoolean("config.invulnerable", false);
        invulnerableToPlayers = cfg.getBoolean("config.invulnerableToPlayers", false);
        glowing = cfg.getBoolean("config.glowing", false);
        gravity = cfg.getBoolean("config.gravity", true);
        nameTagVisible = cfg.getBoolean("config.nametagVisible", false);
        noDamageTicks = cfg.getInt("config.noDamageTicks", 3);
        maximumAir = cfg.getInt("config.maximumAir", 20);
        // Players
        skinLink = cfg.getString("skin");
        if (cfg.contains("skins")) {
            skins = cfg.getStringList("skins");
            Aether.getInstance().getLogger().fine("Loaded " + skins.size() + " skins.");
        }
        Registry<Attribute> attributeRegistry = BuiltInRegistries.ATTRIBUTE;
        // Populate with default for display type
        org.bukkit.entity.EntityType bukkitDisplayType = CraftEntityType.minecraftToBukkit(displayType);
        Attributable attributable = bukkitDisplayType.getDefaultAttributes();
        for (org.bukkit.attribute.Attribute attribute : org.bukkit.Registry.ATTRIBUTE.stream().toList()) {
            Holder<Attribute> attributeHolder = CraftAttribute.bukkitToMinecraftHolder(attribute);
            if (attributeHolder == Attributes.MOVEMENT_SPEED)  {
                attributes.put(attributeHolder, 0.2); // Default is very high here, lets instead hardcode a better default
                continue;
            }
            if (attributable.getAttribute(attribute) == null) continue;
            double bukkitValue = attributable.getAttribute(attribute).getBaseValue();
            if (bukkitValue == 0.0) continue; // Skip attributes with no value
            attributes.put(attributeHolder, bukkitValue);
        }
        // Attributes
        if (cfg.contains("attributes") && cfg.isConfigurationSection("attributes")) {
            for (String key : cfg.getConfigurationSection("attributes").getKeys(false)) {
                ConfigurationSection section = cfg.getConfigurationSection("attributes." + key);
                if (section == null) {
                    Aether.addException(ID, "No configuration found for attribute " + key, "Ensure the attribute exists (see docs)", null);
                    continue;
                }
                String id = section.getString("id");
                if (id == null) {
                    Aether.addException(ID, "No id found for attribute " + key, "Ensure the section includes 'id: '", null);
                    continue;
                }
                double value = section.getDouble("value", Double.NaN);
                if (!Double.isFinite(value)) {
                    Aether.addException(ID, "Invalid value for attribute " + key, "Ensure the section includes a finite value", null);
                    continue;
                }
                Attribute attribute;
                try {
                    attribute = attributeRegistry.get(Identifier.fromNamespaceAndPath("minecraft", id)).get().value();
                } catch (Exception e) {
                    Aether.addException(ID, "Could not find attribute " + id, "Ensure the attribute exists", e);
                    continue;
                }
                Holder<Attribute> attributeHolder;
                try {
                    attributeHolder = attributeRegistry.wrapAsHolder(attribute);
                } catch (Exception e) {
                    Aether.addException(ID, "Unable to find holder for attribute " + id, "Please report this error", e);
                    continue;
                }
                attributes.put(attributeHolder, value);
                configuredAttributes.put(attributeHolder, value);
            }
        }
        // Equipment - Critical, return if it fails
        HItemLibrary itemLibrary = plugin.getItemLibrary();
        if (itemLibrary == null) {
            Aether.addException(ID, "No item library found", "Ensure Hephaestus is installed and working", null);
        }
        try {
            mainHand = itemLibrary.get(NamespacedKey.fromString(cfg.getString("equipment.hand", "minecraft:air")));
        } catch (Exception e) {
            Aether.addException(ID, "Could not find hand item " + cfg.getString("equipment.hand", "minecraft:air"), "Ensure the item exists in the item library", e);
        }
        try {
            offHand = itemLibrary.get(NamespacedKey.fromString(cfg.getString("equipment.offhand", "minecraft:air")));
        } catch (Exception e) {
            Aether.addException(ID, "Could not find offhand item " + cfg.getString("equipment.offhand", "minecraft:air"), "Ensure the item exists in the item library", e);
        }
        try {
            helmet = itemLibrary.get(NamespacedKey.fromString(cfg.getString("equipment.helmet", "minecraft:air")));
        } catch (Exception e) {
            Aether.addException(ID, "Could not find helmet item " + cfg.getString("equipment.helmet", "minecraft:air"), "Ensure the item exists in the item library", e);
        }
        try {
            chest = itemLibrary.get(NamespacedKey.fromString(cfg.getString("equipment.chest", "minecraft:air")));
        } catch (Exception e) {
            Aether.addException(ID, "Could not find chest item " + cfg.getString("equipment.chest", "minecraft:air"), "Ensure the item exists in the item library", e);
        }
        try {
            leggings = itemLibrary.get(NamespacedKey.fromString(cfg.getString("equipment.leggings", "minecraft:air")));
        } catch (Exception e) {
            Aether.addException(ID, "Could not find leggings item " + cfg.getString("equipment.leggings", "minecraft:air"), "Ensure the item exists in the item library", e);
        }
        try {
            boots = itemLibrary.get(NamespacedKey.fromString(cfg.getString("equipment.boots", "minecraft:air")));
        } catch (Exception e) {
            Aether.addException(ID, "Could not find boots item " + cfg.getString("equipment.boots", "minecraft:air"), "Ensure the item exists in the item library", e);
        }
        // Sounds & Messages - We can ignore these
        attackSound = loadSound("attack");
        ambientSound = loadSound("ambient");
        shootSound = loadSound("shoot");
        deathSound = loadSound("death");
        hurtSound = loadSound("hurt");
        ambientMessages = cfg.getStringList("interaction.messages");
        randomTalker = cfg.getBoolean("interaction.randomTalker", false);
        // Combat
        faction = cfg.getString("team", null);

        if (cfg.contains("homeLocation")) {
            ConfigurationSection section = cfg.getConfigurationSection("homeLocation");
            if (section == null) {
                Aether.addException(ID, "No configuration found for homeLocation", "Ensure the configuration is correct and not empty", null);
            } else {
                if (section.contains("x") && section.contains("y") && section.contains("z")) {
                    homeLocation = new BlockPos(section.getInt("x"), section.getInt("y"), section.getInt("z"));
                }
                homeRange = section.getInt("range", 32);
            }
        }

        // AI
        if (cfg.contains("ai.goals")) {
            goalsConfigured = true;
            try {
                goals = GoalLoader.loadGoals(cfg.getStringList("ai.goals"));
            } catch (Exception e) {
                Aether.addException(ID, "Error loading goals for " + ID, "Ensure the goals are properly configured", e);
            }
        }
        if (cfg.contains("ai.targets")) {
            targetsConfigured = true;
            try {
                targets = GoalLoader.loadGoals(cfg.getStringList("ai.targets"));
            } catch (Exception e) {
                Aether.addException(ID, "Error loading targets for " + ID, "Ensure the targets are properly configured", e);
            }
        }
        moves = Move.load(cfg, problem -> Aether.addException(ID, problem, "See ai.moves in docs/npc-configuration.md", null));
        if (cfg.contains("ai.behavior")) {
            behaviorDefinition = BehaviorLoader.load(ID, cfg.getConfigurationSection("ai.behavior"));
        }
        if (cfg.contains("ai.behavior.goalProfiles")) {
            ConfigurationSection profiles = cfg.getConfigurationSection("ai.behavior.goalProfiles");
            if (profiles != null) {
                for (String profileId : profiles.getKeys(false)) {
                    ConfigurationSection profile = profiles.getConfigurationSection(profileId);
                    if (profile == null) {
                        continue;
                    }
                    Set<AEPathfinderGoal> profileGoals = new HashSet<>();
                    Set<AEPathfinderGoal> profileTargets = new HashSet<>();
                    try {
                        if (profile.contains("goals")) {
                            profileGoals = GoalLoader.loadGoals(profile.getStringList("goals"));
                        }
                        if (profile.contains("targets")) {
                            profileTargets = GoalLoader.loadGoals(profile.getStringList("targets"));
                        }
                        behaviorGoalProfiles.put(profileId, new GoalProfile(profileGoals, profileTargets));
                    } catch (Exception e) {
                        Aether.addException(ID, "Error loading behavior goalProfile " + profileId, "Ensure goals/targets in ai.behavior.goalProfiles are valid", e);
                    }
                }
            }
        }

        // Loot
        dropXP = cfg.getInt("loot.xp", 0);
        if (cfg.contains("loot.items")) {
            loot.clear();
            for (String s : cfg.getStringList("loot.items")) {
                Aether.getInstance().getLogger().fine("Parsing loot item " + s);
                String[] split = s.split(";");
                float chance = 100.0f;
                if (split.length == 2) {
                    try {
                        chance = Float.parseFloat(split[1]);
                    } catch (Exception e) {
                        Aether.addException(ID, "Error parsing chance for loot item " + split[0], "Ensure the chance is a valid number", e);
                        continue;
                    }
                }
                HItem hitem = plugin.getItemLibrary().get(NamespacedKey.fromString(split[0]));
                if (hitem == null) {
                    Aether.addException(ID, "Could not find item " + split[0], "Ensure the item exists in the item library", null);
                    continue; // The rest of the file still counts
                }
                loot.put(hitem, chance);
            }
            Aether.getInstance().getLogger().fine("Loaded " + loot.size() + " loot items.");
        }

        // Level System
        loadLevelSystem();

        if (cfg.contains("qxl")) {
            qxlSection = cfg.getConfigurationSection("qxl");
        }

        Aether.getInstance().getLogger().fine("Loaded NPC: " + getID());
        isValid = true;
    }

    private Identifier parseMinecraftEntityType(String input) {
        if (input.contains(":")) {
            return Identifier.tryParse(input);
        }
        return Identifier.fromNamespaceAndPath("minecraft", input);
    }

    public void loadDelayed() {
        script = null; // Not every plugin had registered its actions before the server was up
        SpellLibrary spellbook = Bukkit.getServer().getSpellbookAPI().getLibrary();
        if (spellbook == null) {
            Aether.addException(ID, "No Spellbook found", "Are you running Papyrus?", null);
            return; // Very critical lol
        }
        if (cfg.contains("spells.onDamaged")) {
            ConfigurationSection section = cfg.getConfigurationSection("spells.onDamaged");
            if (section == null || section.getKeys(false).isEmpty()) {
                Aether.addException(ID, "No spells found for onDamaged", "Ensure the configuration is correct and not empty", null);
            } else {
                for (String string : section.getKeys(false)) {
                    SpellCastEntry entry = new SpellCastEntry();
                    if (section.getConfigurationSection(string) == null) {
                        Aether.addException(ID, "No onDamaged config found for spell " + string, "Ensure the configuration is correct", null);
                        continue;
                    }
                    entry.load(ID + " onDamaged", section.getConfigurationSection(string));
                    onDamagedSpells.add(entry);
                }
            }
        }
        if (cfg.contains("spells.onTimer")) {
            ConfigurationSection section = cfg.getConfigurationSection("spells.onTimer");
            if (section == null || section.getKeys(false).isEmpty()) {
                Aether.addException(ID, "No spells found for onTimer", "Ensure the configuration is correct and not empty", null);
            } else {
                for (String string : section.getKeys(false)) {
                    SpellCastEntry entry = new SpellCastEntry();
                    if (section.getConfigurationSection(string) == null) {
                        Aether.addException(ID, "No onTimer config found for spell " + string, "Ensure the configuration is correct", null);
                        continue;
                    }
                    entry.load(ID + " onTimer", section.getConfigurationSection(string));
                    onTimerSpells.add(entry);
                }
            }
        }
        if (cfg.contains("spells.onAttack")) {
            ConfigurationSection section = cfg.getConfigurationSection("spells.onAttack");
            if (section == null || section.getKeys(false).isEmpty()) {
                Aether.addException(ID, "No spells found for onAttack", "Ensure the configuration is correct and not empty", null);
            } else {
                for (String string : section.getKeys(false)) {
                    SpellCastEntry entry = new SpellCastEntry();
                    if (section.getConfigurationSection(string) == null) {
                        Aether.addException(ID, "No onAttack config found for spell " + string, "Ensure the configuration is correct", null);
                        continue;
                    }
                    entry.load(ID + " onAttack", section.getConfigurationSection(string));
                    onAttackSpells.add(entry);
                }
            }
        }
        if (cfg.contains("spells.onDeath")) {
            ConfigurationSection section = cfg.getConfigurationSection("spells.onDeath");
            if (section == null || section.getKeys(false).isEmpty()) {
                Aether.addException(ID, "No spells found for onDeath", "Ensure the configuration is correct and not empty", null);
            } else {
                for (String string : section.getKeys(false)) {
                    SpellCastEntry entry = new SpellCastEntry();
                    if (section.getConfigurationSection(string) == null) {
                        Aether.addException(ID, "No onDeath config found for spell " + string, "Ensure the configuration is correct", null);
                        continue;
                    }
                    entry.load(ID + " onDeath", section.getConfigurationSection(string));
                    onDeathSpells.add(entry);
                }
            }
        }
        if (cfg.contains("spells.onTarget")) {
            ConfigurationSection section = cfg.getConfigurationSection("spells.onTarget");
            if (section == null || section.getKeys(false).isEmpty()) {
                Aether.addException(ID, "No spells found for onTarget", "Ensure the configuration is correct and not empty", null);
            } else {
                for (String string : section.getKeys(false)) {
                    SpellCastEntry entry = new SpellCastEntry();
                    if (section.getConfigurationSection(string) == null) {
                        Aether.log("No configuration found for spell " + string + " in " + ID);
                        continue;
                    }
                    entry.load(ID + " onTarget", section.getConfigurationSection(string));
                    onTargetSpells.add(entry);
                }
            }
        }
    }

    private void loadLevelSystem() {
        if (cfg.contains("weakness") && getWeakness() == null) {
            Aether.addException(ID, "Unknown weakness " + cfg.getString("weakness"), "Use fire, water, earth or air", null);
        }
        if (cfg.isInt("level") && cfg.getInt("level") > 0) {
            fixedLevel = cfg.getInt("level");
        } else if (cfg.contains("level")) {
            Aether.addException(ID, "Invalid fixed mob level", "Set level to a positive integer", null);
        }
        if (cfg.contains("leveling")) {
            ConfigurationSection section = cfg.getConfigurationSection("leveling");
            if (section == null) {
                Aether.addException(ID, "No configuration found for leveling", "Ensure the configuration is correct and not empty", null);
            } else {
                for (String key : section.getKeys(false)) {
                    int level;
                    try {
                        level = Integer.parseInt(key);
                    } catch (Exception e) {
                        Aether.addException(ID, "Invalid level key " + key, "Ensure the level is a valid number", e);
                        continue;
                    }

                    ConfigurationSection levelSection = section.getConfigurationSection(key);
                    if (levelSection == null) {
                        Aether.addException(ID, "No configuration section found for level " + key, "Ensure the level configuration is correct", null);
                        continue;
                    }

                    int weight = levelSection.getInt("weight", 100);

                    Map<org.bukkit.attribute.Attribute, MobAttributeRange> attributeBonuses = new HashMap<>();

                    if (levelSection.contains("attributes")) {
                        ConfigurationSection attrSection = levelSection.getConfigurationSection("attributes");
                        if (attrSection != null) {
                            for (String attrKey : attrSection.getKeys(false)) {
                                ConfigurationSection attrConfig = attrSection.getConfigurationSection(attrKey);
                                if (attrConfig == null) {
                                    Aether.addException(ID, "No configuration found for attribute " + attrKey + " in level " + key, "Ensure the attribute configuration is correct", null);
                                    continue;
                                }

                                String attributeId = attrConfig.getString("id");
                                if (attributeId == null) {
                                    Aether.addException(ID, "No id found for attribute " + attrKey + " in level " + key, "Ensure the attribute configuration includes 'id: '", null);
                                    continue;
                                }

                                org.bukkit.attribute.Attribute bukkitAttribute;
                                try {
                                    bukkitAttribute = org.bukkit.Registry.ATTRIBUTE.get(NamespacedKey.fromString("minecraft:" + attributeId));
                                    if (bukkitAttribute == null) {
                                        throw new IllegalArgumentException("Attribute not found: " + attributeId);
                                    }
                                } catch (Exception e) {
                                    Aether.addException(ID, "Could not find bukkit attribute " + attributeId, "Ensure the attribute exists", e);
                                    continue;
                                }

                                // Check if it's a range or single value
                                if (attrConfig.contains("min") && attrConfig.contains("max")) {
                                    double min = attrConfig.getDouble("min");
                                    double max = attrConfig.getDouble("max");
                                    attributeBonuses.put(bukkitAttribute, new MobAttributeRange(bukkitAttribute, min, max));
                                } else if (attrConfig.contains("value")) {
                                    double value = attrConfig.getDouble("value");
                                    attributeBonuses.put(bukkitAttribute, new MobAttributeRange(bukkitAttribute, value, value));
                                } else {
                                    Aether.addException(ID, "No value or min/max found for attribute " + attrKey + " in level " + key, "Ensure the attribute configuration includes 'value' or 'min'/'max'", null);
                                    continue;
                                }
                            }
                        }
                    }

                    // Load level-based loot
                    MobLevelLoot levelLoot = null;
                    if (levelSection.contains("loot")) {
                        ConfigurationSection lootSection = levelSection.getConfigurationSection("loot");
                        if (lootSection != null) {
                            List<MobLootEntry> lootItems = new ArrayList<>();
                            MobXPRange xpRange = new MobXPRange(0, 0);

                            // Load XP
                            if (lootSection.contains("xp")) {
                                if (lootSection.contains("xp.min") && lootSection.contains("xp.max")) {
                                    int minXP = lootSection.getInt("xp.min");
                                    int maxXP = lootSection.getInt("xp.max");
                                    xpRange = new MobXPRange(minXP, maxXP);
                                } else if (lootSection.contains("xp.value") || lootSection.isInt("xp")) {
                                    int xpValue = lootSection.getInt("xp.value", lootSection.getInt("xp"));
                                    xpRange = new MobXPRange(xpValue, xpValue);
                                }
                            }

                            // Load items
                            if (lootSection.contains("items")) {
                                for (String itemString : lootSection.getStringList("items")) {
                                    Aether.getInstance().getLogger().fine("Parsing level " + level + " loot item " + itemString);
                                    String[] split = itemString.split(";");
                                    float chance = 100.0f;
                                    if (split.length == 2) {
                                        try {
                                            chance = Float.parseFloat(split[1]);
                                        } catch (Exception e) {
                                            Aether.addException(ID, "Error parsing chance for loot item " + split[0] + " in level " + level, "Ensure the chance is a valid number", e);
                                            continue;
                                        }
                                    }
                                    HItem hitem = plugin.getItemLibrary().get(NamespacedKey.fromString(split[0]));
                                    if (hitem == null) {
                                        Aether.addException(ID, "Could not find item " + split[0] + " for level " + level, "Ensure the item exists in the item library", null);
                                        continue;
                                    }
                                    lootItems.add(new MobLootEntry(hitem, chance));
                                }
                            }

                            levelLoot = new MobLevelLoot(level, lootItems, xpRange);
                        }
                    }

                    MobLevelInfo info = new MobLevelInfo(level, attributeBonuses, levelLoot);
                    levelWeights.put(level, weight);
                    levelInfo.put(level, info);
                }
                Aether.getInstance().getLogger().fine("Loaded " + levelInfo.size() + " level configurations for " + ID);
            }
        }
    }

    public boolean hasLevels() {
        return fixedLevel != null || !levelWeights.isEmpty();
    }

    /** The level most of them have, more or less. */
    public int getUsualLevel() {
        if (fixedLevel != null) return fixedLevel;
        int weights = levelWeights.values().stream().mapToInt(Integer::intValue).sum();
        if (weights <= 0) return 1;
        return Math.round(levelWeights.entrySet().stream().mapToInt(entry -> entry.getKey() * entry.getValue()).sum() / (float) weights);
    }

    public int selectRandomLevel() {
        return selectRandomLevel(null);
    }

    public int selectRandomLevel(Integer minLevel) {
        if (fixedLevel != null) {
            return fixedLevel;
        }
        if (levelWeights.isEmpty()) {
            return 1; // Default level
        }
        return HRandom.selectWeightedRandomValue(levelWeights, minLevel);
    }

    /**
     * Gets composite level info for a mob level, finding the best available configuration
     * for each attribute individually. If a specific attribute isn't configured at the
     * exact level, it falls back to the highest configured level below it.
     */
    public MobLevelInfo getCompositeLevelInfoForLevel(int level) {
        if (levelInfo.isEmpty()) {
            return null;
        }

        // Always build composite attribute bonuses by finding best level for each attribute
        // This ensures attributes "fall through" from lower levels when not defined at higher levels
        Map<org.bukkit.attribute.Attribute, MobAttributeRange> compositeAttributes = new HashMap<>();

        // Collect all unique attributes across all levels
        Set<org.bukkit.attribute.Attribute> allAttributes = new HashSet<>();
        for (MobLevelInfo info : levelInfo.values()) {
            allAttributes.addAll(info.baseAttributeBonus().keySet());
        }

        // For each attribute, find the best available level
        for (org.bukkit.attribute.Attribute attribute : allAttributes) {
            int bestLevelForAttribute = -1;

            for (int configuredLevel : levelInfo.keySet()) {
                MobLevelInfo info = levelInfo.get(configuredLevel);
                if (configuredLevel <= level &&
                    info.baseAttributeBonus().containsKey(attribute) &&
                    configuredLevel > bestLevelForAttribute) {
                    bestLevelForAttribute = configuredLevel;
                }
            }

            if (bestLevelForAttribute != -1) {
                MobLevelInfo bestInfo = levelInfo.get(bestLevelForAttribute);
                compositeAttributes.put(attribute, bestInfo.baseAttributeBonus().get(attribute));
            }
        }

        // For loot, use the highest configured level at or below the target level
        MobLevelLoot compositeLoot = null;
        int bestLootLevel = -1;
        for (int configuredLevel : levelInfo.keySet()) {
            if (configuredLevel <= level && configuredLevel > bestLootLevel) {
                MobLevelInfo info = levelInfo.get(configuredLevel);
                if (info.loot() != null) {
                    bestLootLevel = configuredLevel;
                    compositeLoot = info.loot();
                }
            }
        }

        return new MobLevelInfo(level, compositeAttributes, compositeLoot);
    }

    @Override
    public String toString() {
        return "NPCData{" +
                "class=" + entityClass +
                ";displayType=" + displayType +
                ";displayName=" + displayName +
                ";instancable=" + instancable +
                ";modelID=" + modelID +
                ";persistent=" + persistent +
                "}";
    }
}
