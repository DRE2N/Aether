package de.erethon.aether.qxl.objectives;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.events.CreatureInteractEvent;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.questsxl.common.doc.QLoadableDoc;
import de.erethon.questsxl.common.doc.QParamDoc;
import de.erethon.questsxl.common.script.QConfig;
import de.erethon.questsxl.common.script.QTranslatable;
import de.erethon.questsxl.component.objective.ActiveObjective;
import de.erethon.questsxl.component.objective.QBaseObjective;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

@QLoadableDoc(
        value = "interact_mob",
        description = "Objective that requires the player to interact with a specific mob. Currently only right-clicking is supported.",
        shortExample = "interact_mob: mob=bandit",
        longExample = {
                "interact_mob:",
                "  mob: bandit",
                "  tag: quest_bandit_1"
        }
)
public class InteractMobObjective extends QBaseObjective<CreatureInteractEvent> {

    @QParamDoc(name = "mob", description = "The ID of the mob that counts towards this objective", required = true)
    private String mob;
    @QParamDoc(name = "tag", description = "If set, only the mob with the specified tag will count towards this objective", required = false)
    private String tag;

    @Override
    public void check(ActiveObjective active, CreatureInteractEvent event) {
        NPCData data = event.getData();
        if (data == null) return;
        if (!data.getID().equalsIgnoreCase(mob)) return;
        if (tag != null) {
            String eventTag = event.getMob().getMobTag();
            if (eventTag == null || !eventTag.equalsIgnoreCase(tag)) return;
        }
        var player = getRelevantPlayer(active, event.getPlayer());
        if (player != null && conditions(active.getHolder(), player)) checkCompletion(active, this, player);
    }

    @Override
    protected boolean wantsClickOn(Entity entity) {
        AetherBaseMob clicked = QxlInstanceScope.getAetherMob(entity);
        return clicked != null && clicked.getData() != null && clicked.getData().getID().equalsIgnoreCase(mob)
                && (tag == null || tag.equalsIgnoreCase(clicked.getMobTag()));
    }

    @Override
    protected QTranslatable getDefaultDisplayText(Player player) {
        return QTranslatable.fromString("de=Interagiere mit " + (mob != null ? mob : "einem Mob") + "; en=Interact with " + (mob != null ? mob : "a mob"));
    }

    @Override
    public void load(QConfig cfg) {
        super.load(cfg);
        mob = cfg.getString("mob", null);
        tag = cfg.getString("tag", null);
        if (mob == null) {
            throw new IllegalArgumentException("mob is required");
        }
    }

    @Override
    public Class<CreatureInteractEvent> getEventType() {
        return CreatureInteractEvent.class;
    }
}
