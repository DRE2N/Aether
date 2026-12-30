package de.erethon.aether.qxl;

import de.erethon.questsxl.QuestsXL;
import de.erethon.questsxl.common.QComponent;
import de.erethon.questsxl.common.QRegistries;
import de.erethon.questsxl.common.QRegistry;
import de.erethon.questsxl.common.script.QConfigLoader;
import de.erethon.questsxl.component.action.QAction;
import de.erethon.questsxl.component.condition.QCondition;
import de.erethon.questsxl.error.FriendlyError;
import org.bukkit.configuration.ConfigurationSection;

import java.util.Set;

/**
 * The conditions and actions of a kind of creature. They are read once and shared by all mobs of that kind, just like
 * those of a quest are shared by all players.
 */
public final class AetherScript implements QComponent {

    private final String mobId;
    /** A reload of QuestsXL replaces everything that the actions may refer to. */
    private final Object content;

    final Set<QCondition> visibilityConditions;
    final Set<QCondition> spawnConditions;
    final Set<QAction> rightClickActions;
    final Set<QAction> leftClickActions;
    final Set<QAction> deathActions;
    final Set<QAction> spawnActions;
    final Set<QAction> damageActions;
    final Set<QAction> attackActions;

    public AetherScript(String mobId, ConfigurationSection section) {
        this.mobId = mobId;
        content = currentContent();
        visibilityConditions = load("visibilityConditions", section, QRegistries.CONDITIONS);
        spawnConditions = load("spawnConditions", section, QRegistries.CONDITIONS);
        rightClickActions = load("rightClickActions", section, QRegistries.ACTIONS);
        leftClickActions = load("leftClickActions", section, QRegistries.ACTIONS);
        deathActions = load("deathActions", section, QRegistries.ACTIONS);
        spawnActions = load("spawnActions", section, QRegistries.ACTIONS);
        damageActions = load("damageActions", section, QRegistries.ACTIONS);
        attackActions = load("attackActions", section, QRegistries.ACTIONS);
    }

    /** Whether QuestsXL still has the content it was read with. */
    public boolean isCurrent() {
        return content == currentContent();
    }

    private static Object currentContent() {
        return QuestsXL.get().getQuestManager();
    }

    @SuppressWarnings("unchecked")
    private <T extends QComponent> Set<T> load(String slot, ConfigurationSection section, QRegistry<T> registry) {
        try {
            return (Set<T>) QConfigLoader.load(this, slot, section, registry, "aether:" + mobId);
        } catch (Exception e) {
            FriendlyError error = new FriendlyError(mobId, "Failed to load " + slot, e.getMessage(), "Mob ID: " + mobId);
            error.addStacktrace(e.getStackTrace());
            QuestsXL.get().addRuntimeError(error);
            return Set.of();
        }
    }

    @Override
    public QComponent getParent() {
        return null; // A creature is always at the top
    }

    @Override
    public void setParent(QComponent parent) {
    }

    @Override
    public String id() {
        return mobId;
    }
}
