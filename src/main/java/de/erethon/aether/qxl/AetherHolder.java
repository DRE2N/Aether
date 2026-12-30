package de.erethon.aether.qxl;

import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.questsxl.QuestsXL;
import de.erethon.questsxl.common.QComponent;
import de.erethon.questsxl.common.Quester;
import de.erethon.questsxl.component.action.QAction;
import de.erethon.questsxl.component.condition.QCondition;
import de.erethon.questsxl.error.FriendlyError;
import de.erethon.questsxl.player.QPlayer;
import org.bukkit.Location;
import org.bukkit.entity.Player;


/** Lets one mob run the {@link AetherScript} of its creature. */
public class AetherHolder implements QComponent, Quester {

    private final AetherBaseMob mob;

    public AetherHolder(AetherBaseMob mob) {
        this.mob = mob;
    }

    private AetherScript script() {
        return mob.getData().getScript();
    }

    public boolean checkVisibilityConditions(Player player) {
        QPlayer qPlayer = QuestsXL.get().getDatabaseManager().getCurrentPlayer(player);
        if (qPlayer == null) {
            return false;
        }
        for (QCondition condition : script().visibilityConditions) {
            if (!condition.check(qPlayer)) {
                return false;
            }
        }
        return true;
    }

    public boolean checkSpawnConditions() {
        for (QCondition condition : script().spawnConditions) {
            if (!condition.check(this)) {
                return false;
            }
        }
        return true;
    }

    public void onDeath() {
        for (QAction action : script().deathActions) {
            try {
                action.play(this);
            } catch (Exception e) {
                FriendlyError error = new FriendlyError(mob.getData().getID(), "Failed to play death action", e.getMessage(), "Action: " + action.getClass().getSimpleName());
                error.addStacktrace(e.getStackTrace());
                QuestsXL.get().addRuntimeError(error);
            }
        }
    }

    public void onRightClick(Quester quester) {
        for (QAction action : script().rightClickActions) {
            try {
                action.play(quester);
            } catch (Exception e) {
                FriendlyError error = new FriendlyError(mob.getData().getID(), "Failed to play rightClick action", e.getMessage(), "Action: " + action.getClass().getSimpleName());
                error.addStacktrace(e.getStackTrace());
                QuestsXL.get().addRuntimeError(error);
            }
        }
    }

    public void onLeftClick(Quester quester) {
        for (QAction action : script().leftClickActions) {
            try {
                action.play(quester);
            } catch (Exception e) {
                FriendlyError error = new FriendlyError(mob.getData().getID(), "Failed to play leftClick action", e.getMessage(), "Action: " + action.getClass().getSimpleName());
                error.addStacktrace(e.getStackTrace());
                QuestsXL.get().addRuntimeError(error);
            }
        }
    }

    public void onSpawn() {
        for (QAction action : script().spawnActions) {
            try {
                action.play(this);
            } catch (Exception e) {
                FriendlyError error = new FriendlyError(mob.getData().getID(), "Failed to play spawn action", e.getMessage(), "Action: " + action.getClass().getSimpleName());
                error.addStacktrace(e.getStackTrace());
                QuestsXL.get().addRuntimeError(error);
            }
        }
    }

    public void onDamage(Quester quester) {
        for (QAction action : script().damageActions) {
            try {
                action.play(quester);
            } catch (Exception e) {
                FriendlyError error = new FriendlyError(mob.getData().getID(), "Failed to play damage action", e.getMessage(), "Action: " + action.getClass().getSimpleName());
                error.addStacktrace(e.getStackTrace());
                QuestsXL.get().addRuntimeError(error);
            }
        }
    }

    public void onAttack(Quester quester) {
        for (QAction action : script().attackActions) {
            try {
                action.play(quester);
            } catch (Exception e) {
                FriendlyError error = new FriendlyError(mob.getData().getID(), "Failed to play attack action", e.getMessage(), "Action: " + action.getClass().getSimpleName());
                error.addStacktrace(e.getStackTrace());
                QuestsXL.get().addRuntimeError(error);
            }
        }
    }

    @Override
    public String getName() {
        return mob.getScoreboardName();
    }

    @Override
    public Location getLocation() {
        return mob.getBukkitEntity().getLocation();
    }

    @Override
    public QComponent getParent() {
        return null; // Parent is always self for mobs
    }

    @Override
    public void setParent(QComponent qComponent) {

    }

    @Override
    public String id() {
        return mob.getData().getID();
    }
}
