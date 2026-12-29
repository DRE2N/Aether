package de.erethon.aether.qxl.objectives;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.events.MobDeliverItemEvent;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.hephaestus.items.HItem;
import de.erethon.questsxl.common.doc.QLoadableDoc;
import de.erethon.questsxl.common.doc.QParamDoc;
import de.erethon.questsxl.common.script.QConfig;
import de.erethon.questsxl.common.script.QTranslatable;
import de.erethon.questsxl.component.objective.ActiveObjective;
import de.erethon.questsxl.component.objective.QBaseObjective;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

@QLoadableDoc(
        value = "deliver_item",
        description = "Deliver a specific item to a mob to complete this objective.",
        shortExample = "deliver_item: item=minecraft:diamond; amount=5",
        longExample = {
                "deliver_item:",
                "  item: minecraft:diamond # The item that needs to be delivered.",
                "  amount: 5               # The amount of the item that needs to be delivered."
        }
)
public class DeliverItemObjective extends QBaseObjective<MobDeliverItemEvent> {

    @QParamDoc(name = "mob", description = "The ID of the mob to which the item must be delivered.", required = true)
    private String mobID;
    @QParamDoc(name = "item", description = "The Hephaestus ID of the item that needs to be delivered.", required = true)
    private String itemID;
    @QParamDoc(name = "amount", description = "The amount of the item that needs to be delivered.", def = "1")
    private int amount;

    @Override
    protected QTranslatable getDefaultDisplayText(Player player) {
        return null;
    }

    @Override
    public Class<MobDeliverItemEvent> getEventType() {
        return MobDeliverItemEvent.class;
    }

    @Override
    public void check(ActiveObjective activeObjective, MobDeliverItemEvent event) {
        var player = getRelevantPlayer(activeObjective, event.getPlayer());
        if (player == null) return;
        if (!event.getMobID().equalsIgnoreCase(mobID)) {
            return;
        }
        HItem deliveredItem = event.getItem();
        if (deliveredItem.getKey().toString().equalsIgnoreCase(itemID) && event.getAmount() >= amount
                && conditions(activeObjective.getHolder(), player)) {
            event.setAmount(event.getAmount() - amount);
            checkCompletion(activeObjective, this, player);
        }
    }

    @Override
    protected boolean wantsClickOn(Entity entity) {
        AetherBaseMob clicked = QxlInstanceScope.getAetherMob(entity);
        return clicked != null && clicked.getData() != null && clicked.getData().getID().equalsIgnoreCase(mobID);
    }

    @Override
    public void load(QConfig cfg) {
        super.load(cfg);
        itemID = cfg.getString("item");
        mobID = cfg.getString("mob");
        amount = cfg.getInt("amount", 1);
    }
}
