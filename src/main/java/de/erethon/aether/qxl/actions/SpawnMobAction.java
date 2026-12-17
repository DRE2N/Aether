package de.erethon.aether.qxl.actions;

import de.erethon.aether.Aether;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.CreatureManager;
import de.erethon.aether.creature.NPCData;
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
        }, (request, exception) -> failEventSpawn(event, request.point(), exception));
    }

    private void spawnEventMob(QEvent event, SpawnRequest request) throws ReflectiveOperationException {
        AetherBaseMob mob = QxlMobSpawner.create(npcData, request.point(), overrideLevel);
        try {
            if (mob.isRemoved()) throw new IllegalStateException("The mob rejected its spawn.");
            mob.setInstanceScope(request.instanceScope());
            placeEventMob(event, mob, request.point());
            QxlMobSpawner.addEventMob(mob, event);
            if (tag != null) mob.setMobTag(tag);
            if (scalesHealth()) scaleHealth(mob, participantFactor(event));
            if (homeRange == null) QxlMobSpawner.setDefaultEventHome(mob, event);
            else if (homeRange == -1) mob.clearHome();
            else mob.setHomeTo(mob.blockPosition(), homeRange);
        } catch (RuntimeException exception) {
            mob.discard();
            throw exception;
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
        int players = Math.max(event.getPlayersInRange().size(), event.getParticipants().size());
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
            if (EncounterSpawnPlacement.placeIncidentMob(level, mob, origin)) return;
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
        if (npcData == null) { // Legacy support
            npcData = creatureManager.getByID(cfg.getString("id"));
        }
        if (npcData == null) {
            throw new IllegalArgumentException("NPCData with id " + cfg.getString("mob") + " not found.");
        }
    }
}
