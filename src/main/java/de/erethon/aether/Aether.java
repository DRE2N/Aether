package de.erethon.aether;

import java.text.MessageFormat;
import java.util.PropertyResourceBundle;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.translation.GlobalTranslator;
import net.kyori.adventure.translation.TranslationStore;
import de.erethon.aether.commands.CommandCache;
import de.erethon.aether.combat.BroodSettings;
import de.erethon.aether.combat.CryptSettings;
import de.erethon.aether.combat.GildedSettings;
import de.erethon.aether.combat.LeshySettings;
import de.erethon.aether.combat.MobAttributeCurve;
import de.erethon.aether.combat.MobRanks;
import de.erethon.aether.combat.MobSettingsRegistry;
import de.erethon.aether.combat.StrixSettings;
import de.erethon.aether.combat.TwinsSettings;
import de.erethon.aether.creature.ActiveCreatureManager;
import de.erethon.aether.creature.CreatureManager;
import de.erethon.aether.creature.MineSkinFetcher;
import de.erethon.aether.creature.ModelledMob;
import de.erethon.aether.creature.SkinCache;
import de.erethon.aether.creature.boss.AlgatusBoss;
import de.erethon.aether.creature.boss.BroodmotherBoss;
import de.erethon.aether.creature.boss.GildedBoss;
import de.erethon.aether.creature.boss.LeshyBoss;
import de.erethon.aether.creature.boss.StrixBailiff;
import de.erethon.aether.creature.boss.StrixBoss;
import de.erethon.aether.creature.boss.StrixFigurine;
import de.erethon.aether.creature.boss.StrixMurmillo;
import de.erethon.aether.creature.boss.StrixRetiarius;
import de.erethon.aether.creature.boss.TwinsBoss;
import de.erethon.aether.creature.boss.ZamuelBoss;
import de.erethon.aether.creature.hellhound.Hellhound;
import de.erethon.aether.listener.EntityListener;
import de.erethon.aether.listener.PlayerListener;
import de.erethon.aether.qxl.actions.HideMobAction;
import de.erethon.aether.qxl.actions.RemoveMobAction;
import de.erethon.aether.qxl.actions.WalkMobAction;
import de.erethon.aether.qxl.actions.ShowMobAction;
import de.erethon.aether.qxl.actions.SpawnMobAction;
import de.erethon.aether.qxl.actions.SpawnerAction;
import de.erethon.aether.qxl.conditions.CharacterLevelCondition;
import de.erethon.aether.qxl.objectives.DeliverItemObjective;
import de.erethon.aether.qxl.objectives.InteractMobObjective;
import de.erethon.aether.qxl.objectives.KillMobObjective;
import de.erethon.aether.qxl.objectives.TimedDefenseObjective;
import de.erethon.aether.spawning.MobCamps;
import de.erethon.aether.spawning.MobSpawnConfig;
import de.erethon.aether.spawning.NaturalSpawningListener;
import de.erethon.aether.spawning.SpawnerManager;
import de.erethon.aether.tools.ErrorEntry;
import de.erethon.bedrock.chat.MessageUtil;
import de.erethon.bedrock.command.ECommandCache;
import de.erethon.bedrock.compatibility.Internals;
import de.erethon.bedrock.plugin.EPlugin;
import de.erethon.bedrock.plugin.EPluginSettings;
import de.erethon.hephaestus.Hephaestus;
import de.erethon.hephaestus.items.HItemLibrary;
import de.erethon.questsxl.QuestsXL;
import de.erethon.questsxl.common.QRegistries;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.attributes.Attribute;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Aether extends EPlugin implements Listener {

    private TranslationStore.StringBased<MessageFormat> translations;

    static Aether instance;

    public static File MOBDATA;
    public static File MODELS;
    public static File CREATURES;
    public static File SPAWNERS;
    public static File SKINS;
    NamespacedKey key = new NamespacedKey(this, "aether");

    ECommandCache commands;
    CreatureManager creatureManager;
    ActiveCreatureManager activeCreatureManager;
    SkinCache skinCache;
    PlayerListener playerListener;
    EntityListener entityListener;
    NaturalSpawningListener naturalSpawningListener;
    SpawnerManager spawnerManager;
    MobSpawnConfig mobSpawnConfig;
    private MobCamps mobCamps;
    private Map<Holder<Attribute>, MobAttributeCurve> mobAttributeCurves = Map.of();
    private MobRanks mobRanks = MobRanks.NONE;
    private static final String MOB_ATTRIBUTE_CURVES_FILE = "mob-attribute-curves.yml";
    private static final int ERRORS_IN_CHAT = 10;

    private Hephaestus hephaestusPlugin;
    private HItemLibrary hitemLibrary;

    private static final List<ErrorEntry> errors = new ArrayList<>();
    private static final Set<String> reported = ConcurrentHashMap.newKeySet();

    public static boolean AETHER_DEBUG_MODE = false;

    public Aether() {
        settings = EPluginSettings.builder()
                .economy(true)
                .internals(Internals.v1_16_R3)
                .build();
    }

    public static List<ErrorEntry> getErrors() {
        return errors;
    }

    /** The same error is only reported once until the next reload. Mobs can run into it many times a second. */
    public static void addException(String locationIdentifier, String errorMessage,  String friendlyMessage, @Nullable Exception e) {
        if (!reported.add(locationIdentifier + "\n" + errorMessage)) return;
        if (e == null) {
            errors.add(new ErrorEntry(locationIdentifier, friendlyMessage, errorMessage, null));
            Aether.log(errorMessage);
            return;
        }
        errors.add(new ErrorEntry(locationIdentifier, friendlyMessage, errorMessage, e.getStackTrace()));
        Aether.log(errorMessage);
        e.printStackTrace();
    }


    @Override
    public void onLoad() {
        instance = this;
        hephaestusPlugin = (Hephaestus) Bukkit.getPluginManager().getPlugin("Hephaestus");
        hitemLibrary = hephaestusPlugin.getLibrary();
        CREATURES = new File(getDataFolder(), "creatures");
        if (!CREATURES.exists()) {
            CREATURES.mkdir();
        }
        CreatureManager.loadEarly(CREATURES); // We need to register class mappings before the world is loaded
    }

    @Override
    public void onEnable() {
        super.onEnable();
        if (!compat.isPaper()) {
            Aether.log("Please use Paper. https://papermc.io/");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        if (!getDataFolder().exists()) {
            getDataFolder().mkdir();
        }

        de.erethon.aether.ai.goals.CombatPerception.start(this);
        MODELS = new File(getDataFolder(), "models");
        if (!MODELS.exists()) {
            MODELS.mkdir();
        }

        SPAWNERS = new File(getDataFolder(), "spawners");
        if (!SPAWNERS.exists()) {
            SPAWNERS.mkdir();
        }
        SKINS = new File(getDataFolder(), "skinCache.yml");
        if (!SKINS.exists()) {
            try {
                SKINS.createNewFile();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        registerMobSettings();
        loadMobAttributeCurves();
        creatureManager = new CreatureManager();
        activeCreatureManager = new ActiveCreatureManager();
        playerListener = new PlayerListener();
        entityListener = new EntityListener(this);
        skinCache = new SkinCache(SKINS);
        spawnerManager = new SpawnerManager();
        saveDefaultConfig();
        mobSpawnConfig = new MobSpawnConfig();
        if (Bukkit.getPluginManager().isPluginEnabled("Factions")) {
            naturalSpawningListener = new NaturalSpawningListener();
            mobCamps = new MobCamps(this, mobSpawnConfig);
            Bukkit.getPluginManager().registerEvents(naturalSpawningListener, this);
            for (var world : Bukkit.getWorlds()) {
                ((CraftWorld) world).getHandle().setSurfaceSpawning(true);
            }
        } else {
            getLogger().warning("Factions is unavailable; region-aware natural spawning is disabled.");
        }


        //Bukkit.getPluginManager().registerEvents(npcManager, this);
        Bukkit.getPluginManager().registerEvents(playerListener, this);
        Bukkit.getPluginManager().registerEvents(entityListener, this);

        loadTranslations();
        commands = new CommandCache(this);
        setCommandCache(commands);
        commands.register(this);
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onFinishStartup(ServerLoadEvent event) {
                if (event.getType() == ServerLoadEvent.LoadType.STARTUP) {
                    loadDelayedCreatures();
                }
            }
        }, this);
        QuestsXL questsXL = (QuestsXL) Bukkit.getPluginManager().getPlugin("QuestsXL");
        if (questsXL != null) {
            questsXL.registerComponent(QRegistries.ACTIONS, "spawn_mob", SpawnMobAction::new);
            questsXL.registerComponent(QRegistries.ACTIONS, "spawner", SpawnerAction::new);
            questsXL.registerComponent(QRegistries.ACTIONS, "walk_mob", WalkMobAction::new);
            questsXL.registerComponent(QRegistries.ACTIONS, "show_mob", ShowMobAction::new);
            questsXL.registerComponent(QRegistries.ACTIONS, "hide_mob", HideMobAction::new);
            questsXL.registerComponent(QRegistries.ACTIONS, "remove_mob", RemoveMobAction::new);
            questsXL.registerComponent(QRegistries.CONDITIONS, "character_level", CharacterLevelCondition::new);
            questsXL.registerComponent(QRegistries.OBJECTIVES, "deliver_item", DeliverItemObjective::new);
            questsXL.registerComponent(QRegistries.OBJECTIVES, "kill_mob", KillMobObjective::new);
            questsXL.registerComponent(QRegistries.OBJECTIVES, "timed_defense", TimedDefenseObjective::new);
            questsXL.registerComponent(QRegistries.OBJECTIVES, "escort_mob", de.erethon.aether.qxl.objectives.EscortMobObjective::new);
            questsXL.registerComponent(QRegistries.OBJECTIVES, "interact_mob", InteractMobObjective::new);
        }
    }

    /** What can be set for single mobs. Hermes shows the fields of everything that is registered here. */
    private void registerMobSettings() {
        MobSettingsRegistry.register(ModelledMob.class, ModelledMob.MELEE);
        MobSettingsRegistry.register(Hellhound.class, ModelledMob.MELEE);
        MobSettingsRegistry.register(BroodmotherBoss.class, BroodSettings.SETTINGS);
        MobSettingsRegistry.register(GildedBoss.class, GildedSettings.SETTINGS);
        MobSettingsRegistry.register(ZamuelBoss.class, CryptSettings.ZAMUEL);
        MobSettingsRegistry.register(AlgatusBoss.class, CryptSettings.ALGATUS);
        MobSettingsRegistry.register(StrixBoss.class, StrixSettings.SETTINGS);
        MobSettingsRegistry.register(LeshyBoss.class, LeshySettings.SETTINGS);
        MobSettingsRegistry.register(TwinsBoss.class, TwinsSettings.SETTINGS);
        MobSettingsRegistry.register(StrixBailiff.class, StrixSettings.BAILIFF_ATTACKS);
        MobSettingsRegistry.register(StrixFigurine.class, StrixSettings.FIGURINE_ATTACKS);
        MobSettingsRegistry.register(StrixMurmillo.class, StrixSettings.MURMILLO_ATTACKS);
        MobSettingsRegistry.register(StrixRetiarius.class, StrixSettings.RETIARIUS_ATTACKS);
    }

    private void loadTranslations() {
        translations = TranslationStore.messageFormat(Key.key("aether", "messages"));
        translations.defaultLocale(Locale.ENGLISH);
        for (Locale locale : List.of(Locale.ENGLISH, Locale.GERMAN)) {
            try (var reader = new InputStreamReader(getResource("lang/" + locale.getLanguage() + ".properties"), StandardCharsets.UTF_8)) {
                translations.registerAll(locale, new PropertyResourceBundle(reader), true);
            } catch (IOException e) {
                throw new IllegalStateException("Could not read the messages for " + locale, e);
            }
        }
        GlobalTranslator.translator().addSource(translations);
    }

    @Override
    public void onDisable() {
        if (translations != null) GlobalTranslator.translator().removeSource(translations);
        de.erethon.aether.ai.goals.CombatPerception.stop();
        de.erethon.aether.ai.tactics.TacticsDebug.stop();
        if (naturalSpawningListener != null) {
            for (var world : Bukkit.getWorlds()) {
                ((CraftWorld) world).getHandle().setSurfaceSpawning(false);
            }
        }
        MineSkinFetcher.stop();
        skinCache.saveCache();
    }
    
    public void reload() {
        de.erethon.aether.ai.goals.CombatPerception.invalidateDecisions();
        errors.clear();
        reported.clear();
        loadMobAttributeCurves();
        creatureManager.reload();
        reloadMobSpawns();
        spawnerManager.reloadSpawners();
        skinCache.refresh();
        if (errors.isEmpty()) {
            return;
        }
        MessageUtil.broadcastMessageIf("<red>Encountered errors during Aether reload: ", player -> player.hasPermission("aether.admin"));
        errors.stream().limit(ERRORS_IN_CHAT).forEach(this::sendNiceErrorToAdmins);
        if (errors.size() > ERRORS_IN_CHAT) {
            MessageUtil.broadcastMessageIf("<gray>" + (errors.size() - ERRORS_IN_CHAT) + " more are in the console.", player -> player.hasPermission("aether.admin"));
        }
    }

    public MobRanks getMobRanks() {
        return mobRanks;
    }

    public Map<Holder<Attribute>, MobAttributeCurve> getMobAttributeCurves() {
        return mobAttributeCurves;
    }

    private void loadMobAttributeCurves() {
        try (var reader = new InputStreamReader(getResource(MOB_ATTRIBUTE_CURVES_FILE), StandardCharsets.UTF_8)) {
            YamlConfiguration bundled = new YamlConfiguration();
            bundled.load(reader);
            Map<Holder<Attribute>, MobAttributeCurve> curves = MobAttributeCurve.load(bundled);
            if (mobAttributeCurves.isEmpty()) {
                mobAttributeCurves = Map.copyOf(curves);
            }
            File file = new File(getDataFolder(), MOB_ATTRIBUTE_CURVES_FILE);
            if (!file.exists()) {
                saveResource(MOB_ATTRIBUTE_CURVES_FILE, false);
            }
            YamlConfiguration config = new YamlConfiguration();
            config.load(file);
            curves.putAll(MobAttributeCurve.load(config));
            mobAttributeCurves = Map.copyOf(curves);
            mobRanks = MobRanks.load(config.contains("ranks") ? config : bundled);
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException e) {
            addException(MOB_ATTRIBUTE_CURVES_FILE, "Could not load mob attribute curves: " + e.getMessage(),
                    "Correct the curve configuration and reload Aether", null);
        }
    }

    private void loadDelayedCreatures() {
        BukkitRunnable runnable = new BukkitRunnable() {
            @Override
            public void run() {
                creatureManager.loadDelayed();
            }
        };
        runnable.runTaskLater(this, 60);
        MessageUtil.broadcastMessageIf("<green>Aether has started up and is now ready.", player -> player.hasPermission("aether.admin"));
    }
    
    private void sendNiceErrorToAdmins(ErrorEntry entry) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.hasPermission("aether.admin")) {
                Component dash = Component.text("- ", NamedTextColor.DARK_GRAY);
                Component hover = getHoverComponent(entry);
                Component error = Component.text(entry.errorMessage(), NamedTextColor.RED).hoverEvent(hover);
                Component message = dash.append(error).append(Component.text(" at " + entry.locationIdentifier(), NamedTextColor.GRAY));
                player.sendMessage(message);
            }
        }
    }

    private static @NotNull Component getHoverComponent(ErrorEntry entry) {
        Component stackTrace = Component.empty();
        if (entry.stackFrames() == null) {
            return  Component.text("Hint: ", NamedTextColor.GRAY).append(Component.text(entry.friendlyMessage(), NamedTextColor.RED));
        }
        int maxDepth = 5;
        for (StackTraceElement element : entry.stackFrames()) {
            stackTrace = stackTrace.append(Component.text(element.toString(), NamedTextColor.GRAY).append(Component.newline()));
            maxDepth--;
            if (maxDepth == 0) {
                break;
            }
        }
        return Component.text("Hint: ", NamedTextColor.GRAY).append(Component.text(entry.friendlyMessage(), NamedTextColor.RED)).append(Component.newline()).append(Component.newline()).append(Component.text("Stacktrace: ", NamedTextColor.GRAY)).append(Component.newline()).append(stackTrace);
    }

    public static void debug(String string) {
        Aether.getInstance().getLogger().info(string);
    }

    public static Aether getInstance() {
        return instance;
    }

    public ActiveCreatureManager getActiveCreatureManager() {
        return activeCreatureManager;
    }

    public CreatureManager getCreatureManager() {
        return creatureManager;
    }

    public SpawnerManager getSpawnerManager() {
        return spawnerManager;
    }

    public SkinCache getSkinCache() {
        return skinCache;
    }

    public HItemLibrary getItemLibrary() {
        return hitemLibrary;
    }

    public void registerTranslation(String key, Locale locale, String translation) {
        hephaestusPlugin.getTranslationManager().registerTranslation(key, locale, translation);
        getLogger().fine("Registered translation " + key + " for locale " + locale + " with text: " + translation);
    }

    public MobSpawnConfig getMobSpawnConfig() {
        return mobSpawnConfig;
    }

    /** @return null without Factions */
    public MobCamps getMobCamps() {
        return mobCamps;
    }

    public void reloadMobSpawns() {
        reloadConfig();
        mobSpawnConfig = new MobSpawnConfig();
        if (mobCamps != null) {
            mobCamps.stop();
            mobCamps = null;
        }
        if (naturalSpawningListener != null) {
            HandlerList.unregisterAll(naturalSpawningListener);
            naturalSpawningListener = null;
        }
        if (Bukkit.getPluginManager().isPluginEnabled("Factions")) {
            naturalSpawningListener = new NaturalSpawningListener();
            mobCamps = new MobCamps(this, mobSpawnConfig);
            Bukkit.getPluginManager().registerEvents(naturalSpawningListener, this);
            for (var world : Bukkit.getWorlds()) {
                ((CraftWorld) world).getHandle().setSurfaceSpawning(true);
            }
        }
    }


    public NamespacedKey getKey() {
        return key;
    }
    
    public static void log(String msg) {
        getInstance().getLogger().info(msg);
    }
}
