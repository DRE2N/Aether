package de.erethon.aether.qxl.actions;

import de.erethon.aether.Aether;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.CreatureManager;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.qxl.LeaderTraits;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.aether.qxl.QxlMobSpawner;
import de.erethon.aether.spawning.EncounterSpawnPlacement;
import de.erethon.questsxl.QuestsXL;
import de.erethon.questsxl.common.Quester;
import de.erethon.questsxl.common.doc.QLoadableDoc;
import de.erethon.questsxl.common.doc.QParamDoc;
import de.erethon.questsxl.common.script.ExecutionContext;
import de.erethon.questsxl.common.script.QConfig;
import de.erethon.questsxl.common.script.QLocation;
import de.erethon.questsxl.common.script.QTranslatable;
import de.erethon.questsxl.component.action.QBaseAction;
import de.erethon.questsxl.content.ComponentValidationContributor;
import de.erethon.questsxl.error.FriendlyError;
import de.erethon.questsxl.livingworld.QEvent;
import net.minecraft.server.level.ServerLevel;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@QLoadableDoc(
        value = "spawn_mob",
        description = "Spawns a mob at a specified location.",
        shortExample = "spawn_mob: mob=bandit; x=~30; y=64; z=~-15; level=5",
        longExample = {
                "spawn_mob:",
                "  mob: bandit",
                "  tag: guard_leader",
                "  level: 69",
                "  homeRange: 32",
                "  location:",
                "    x: 1",
                "    y: 2",
                "    z: 3",
        }
)
public class SpawnMobAction extends QBaseAction implements ComponentValidationContributor {

    Aether aether = Aether.getInstance();
    CreatureManager creatureManager = aether.getCreatureManager();

    @QParamDoc(name ="mob", description = "The ID of the mob to spawn", required = true)
    NPCData npcData = null;
    @QParamDoc(name = "location", description = "The QLocation to spawn the mob at", required = true)
    QLocation location = null;
    @QParamDoc(name = "homeRange", description = "Overrides the home range around the spawn point. Event mobs default to the event range capped at 32 blocks, and stay within 12 blocks while idle. Use -1 for no home.")
    Integer homeRange;
    @QParamDoc(name = "level", description = "Override the mob's level. Default: -1 (no override)")
    int overrideLevel = -1;
    @QParamDoc(name ="amount", description = "The amount of mobs to spawn", def="1")
    int amount = 1;
    @QParamDoc(name = "tag" , description = "Tag the spawned mob with an ID to be able to reference it later")
    String tag = null;
    @QParamDoc(name = "scale", description = "Event only: scale by the players at the event, with 10 as the baseline and 40 as the cap. none, amount (more adds), health (tougher boss) or both.", def = "none")
    String scale = "none";

    @QParamDoc(name = "name", description = "A name for this one mob, which players also see from further away. Either plain or as en=...; de=...")
    String name = null;
    @QParamDoc(name = "size", description = "Multiplies the size of the body, from 0.5 to 3", def = "1")
    double size = 1;
    @QParamDoc(name = "optional", description = "Event only: the event goes on without a mob if there is no room for it. Not for mobs that an objective needs", def = "false")
    boolean optional = false;
    @QParamDoc(name = "health", description = "Event only: multiplies the health", def = "1")
    double health = 1;
    @QParamDoc(name = "damage", description = "Event only: multiplies the damage", def = "1")
    double damage = 1;
    @QParamDoc(name = "speed", description = "Event only: multiplies the walking speed", def = "1")
    double speed = 1;
    @QParamDoc(name = "traits", description = "Event only: calls_archers (calls two helpers once it is hurt) and flees_once (runs away for a moment and heals), separated by commas")
    List<String> traits = List.of();
    @QParamDoc(name = "helper", description = "The mob that comes with calls_archers")
    NPCData helper = null;
    @QParamDoc(name = "captiveOf", description = "Event only: the mob is held by mobs of this ID. It stands still, and they leave it alone")
    NPCData captor = null;

    private static final org.bukkit.NamespacedKey OWN_STRENGTH = new org.bukkit.NamespacedKey("aether", "own_strength");
    private static final int SCALE_BASELINE = 10;
    private static final int SCALE_CAP = 40;
    private static final net.minecraft.resources.Identifier SCALE_MODIFIER = net.minecraft.resources.Identifier.fromNamespaceAndPath("aether", "event_participant_scaling");

    @Override
    public List<List<String>> requiredParameterGroups() {
        return List.of(List.of("mob", "id"));
    }

    @Override
    public void playInternal(Quester quester) {
        if (!conditions(quester)) return;
        QEvent event = eventContext(quester);
        if (event != null) {
            spawnEventBatch(quester, event);
            return;
        }
        for (int i = 0; i < amount; i++) {
            Location spawnLocation = location.get(quester.getLocation());
            Set<String> scopes = QxlInstanceScope.getSpawnScopes(quester, spawnLocation);
            if (scopes.isEmpty()) {
                spawnQuestMob(spawnLocation, null);
            } else {
                for (String scope : scopes) spawnQuestMob(spawnLocation, scope);
            }
        }
        onFinish(quester);
    }

    private void spawnEventBatch(Quester quester, QEvent event) {
        var scope = event.getStageTasks();
        if (scope == null || scope.isClosed()) return;
        List<SpawnRequest> requests = new ArrayList<>();
        try {
            double factor = participantFactor(event);
            int count = scalesAmount() ? Math.max(1, (int) Math.round(amount * factor)) : amount;
            for (int i = 0; i < count; i++) {
                Location point = location.get(quester.getLocation());
                Set<String> scopes = event.isIncident() ? Set.of() : QxlInstanceScope.getSpawnScopes(quester, point);
                if (scopes.isEmpty()) requests.add(new SpawnRequest(point, null));
                else for (String instanceScope : scopes) requests.add(new SpawnRequest(point, instanceScope));
            }
        } catch (RuntimeException exception) {
            failEventSpawn(event, null, exception);
            return;
        }
        var variables = ExecutionContext.snapshotVariables();
        var contributors = event.getActionContributors();
        QxlMobSpawner.spawnBatch(scope, requests, request -> spawnEventMob(event, request), () -> {
            try (var frame = ExecutionContext.rebind(quester, this)) {
                ExecutionContext.publishVariables(variables);
                event.withObjectiveContributors(contributors, () -> onFinish(quester));
            }
        }, (request, exception) -> failEventSpawn(event, request.point(), exception), optional);
    }

    private void spawnEventMob(QEvent event, SpawnRequest request) throws ReflectiveOperationException {
        AetherBaseMob mob = QxlMobSpawner.create(npcData, request.point(), overrideLevel);
        try {
            if (mob.isRemoved()) throw new IllegalStateException("The mob rejected its spawn.");
            mob.setInstanceScope(request.instanceScope());
            appear(mob);
            placeEventMob(event, mob, request.point());
            QxlMobSpawner.addEventMob(mob, event);
            if (tag != null) mob.setMobTag(tag);
            if (scalesHealth()) scaleHealth(mob, participantFactor(event));
            if (homeRange == null) QxlMobSpawner.setDefaultEventHome(mob, event);
            else if (homeRange == -1) mob.clearHome();
            else mob.setHomeTo(mob.blockPosition(), homeRange);
            personalize(event, mob);
        } catch (RuntimeException exception) {
            mob.discard();
            throw exception;
        }
    }

    /** What the nameplate and the search for enough room need to know before the mob is in the world. */
    private void appear(AetherBaseMob mob) {
        mob.setSize(size);
        if (name == null) return;
        mob.setOwnName(QTranslatable.fromString(name).get().color(net.kyori.adventure.text.format.NamedTextColor.GOLD));
        mob.setCustomNameVisible(true);
        mob.showNameFromAfar();
    }

    private void personalize(QEvent event, AetherBaseMob mob) {
        multiply(mob, org.bukkit.attribute.Attribute.MAX_HEALTH, health);
        multiply(mob, org.bukkit.attribute.Attribute.MOVEMENT_SPEED, speed);
        multiply(mob, org.bukkit.attribute.Attribute.ADVANTAGE_PHYSICAL, damage);
        multiply(mob, org.bukkit.attribute.Attribute.ADVANTAGE_MAGICAL, damage);
        if (health != 1) mob.setHealth(mob.getMaxHealth());
        if (captor != null) {
            mob.clearAllAIGoals();
            mob.clearHome();
            mob.setFaction(captor.getFaction());
        }
        if (!traits.isEmpty()) LeaderTraits.watch(event.getStageTasks(), event, mob, traits, helper, overrideLevel);
    }

    private static void multiply(AetherBaseMob mob, org.bukkit.attribute.Attribute attribute, double factor) {
        var instance = factor == 1 ? null : mob.getBukkitLivingEntity().getAttribute(attribute);
        if (instance != null) {
            instance.addTransientModifier(new org.bukkit.attribute.AttributeModifier(OWN_STRENGTH, factor - 1, org.bukkit.attribute.AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    private boolean scalesAmount() {
        return scale.equals("amount") || scale.equals("both");
    }

    private boolean scalesHealth() {
        return scale.equals("health") || scale.equals("both");
    }

    /** Players at the event relative to the baseline, between a quarter and the cap. */
    private static double participantFactor(QEvent event) {
        int players = Math.max(event.getAssumedPlayers(), Math.max(event.getPlayersInRange().size(), event.getParticipants().size()));
        return Math.clamp(players, SCALE_BASELINE / 4, SCALE_CAP) / (double) SCALE_BASELINE;
    }

    private static void scaleHealth(AetherBaseMob mob, double factor) {
        var health = mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (health == null || factor == 1) return;
        health.addOrReplacePermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(SCALE_MODIFIER, factor - 1,
                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        mob.setHealth(mob.getMaxHealth());
    }

    private void spawnQuestMob(Location point, String instanceScope) {
        try {
            AetherBaseMob mob = QxlMobSpawner.create(npcData, point, overrideLevel);
            mob.setInstanceScope(instanceScope);
            appear(mob);
            mob.addToWorld();
            if (mob.isRemoved()) return;
            if (tag != null) mob.setMobTag(tag);
            if (homeRange != null && homeRange != -1) mob.setHomeTo(mob.blockPosition(), homeRange);
        } catch (Exception exception) {
            reportSpawnError(exception);
        }
    }

    private void failEventSpawn(QEvent event, Location point, Exception exception) {
        reportSpawnError(exception);
        String reason = "Could not spawn " + npcData.getID() + " at " + (point == null ? location : point)
                + " (" + exception.getMessage() + ")";
        event.getTrace().add("failure", reason);
        aether.getLogger().warning(event.getId() + ": " + reason);
        event.stop(true);
    }

    private void reportSpawnError(Exception exception) {
        QuestsXL.get().addRuntimeError(new FriendlyError(id, "Failed to spawn mob", exception.getMessage(),
                "Mob ID: " + npcData.getID()).addStacktrace(exception.getStackTrace()));
    }

    private record SpawnRequest(Location point, String instanceScope) {}

    private void placeEventMob(QEvent event, AetherBaseMob mob, Location origin) {
        ServerLevel level = (ServerLevel) mob.level();
        if (event.isIncident()) {
            if (EncounterSpawnPlacement.placeIncidentMob(level, mob, origin,
                    QuestsXL.get().getEventManager().getIncidentManager().isRegional(event))) return;
        } else {
            Location point = EncounterSpawnPlacement.findEventPosition(level, mob, origin);
            if (point != null) {
                mob.snapTo(point.getX(), point.getY(), point.getZ(), point.getYaw(), point.getPitch());
                return;
            }
        }
        throw new QxlMobSpawner.PlacementUnavailable("No eligible spawn position near the scripted point.");
    }

    @Override
    public void load(QConfig cfg) {
        super.load(cfg);
        location = cfg.getQLocation("location");
        npcData = creatureManager.getByID(cfg.getString("mob"));
        overrideLevel = cfg.getInt("level", -1);
        tag = cfg.getString("tag", null);
        homeRange = cfg.contains("homeRange") ? cfg.getInt("homeRange") : null;
        amount = cfg.getInt("amount", 1);
        scale = cfg.getString("scale", "none").toLowerCase(java.util.Locale.ROOT);
        if (!List.of("none", "amount", "health", "both").contains(scale)) {
            throw new IllegalArgumentException("scale must be none, amount, health or both, not " + scale + ".");
        }
        name = cfg.getString("name", null);
        optional = cfg.getBoolean("optional", false);
        size = cfg.getDouble("size", 1);
        if (size < 0.5 || size > 3) throw new IllegalArgumentException("size must be between 0.5 and 3.");
        health = factor(cfg, "health");
        damage = factor(cfg, "damage");
        speed = factor(cfg, "speed");
        traits = java.util.Arrays.stream(cfg.getString("traits", "").split(",")).map(String::strip).filter(trait -> !trait.isEmpty()).toList();
        LeaderTraits.requireKnown(traits);
        helper = mob(cfg, "helper");
        captor = mob(cfg, "captiveOf");
        if (npcData == null) { // Legacy support
            npcData = creatureManager.getByID(cfg.getString("id"));
        }
        if (npcData == null) {
            throw new IllegalArgumentException("NPCData with id " + cfg.getString("mob") + " not found.");
        }
    }

    private static double factor(QConfig cfg, String key) {
        double value = cfg.getDouble(key, 1);
        if (value < 0.1 || value > 100) throw new IllegalArgumentException(key + " must be between 0.1 and 100.");
        return value;
    }

    private NPCData mob(QConfig cfg, String key) {
        String mobId = cfg.getString(key, null);
        NPCData found = mobId == null ? null : creatureManager.getByID(mobId);
        if (mobId != null && found == null) throw new IllegalArgumentException("Unknown mob " + mobId + " for " + key + ".");
        return found;
    }
}
