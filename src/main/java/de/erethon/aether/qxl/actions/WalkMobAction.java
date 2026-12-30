package de.erethon.aether.qxl.actions;

import de.erethon.aether.Aether;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.CreatureManager;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.questsxl.QuestsXL;
import de.erethon.questsxl.common.Quester;
import de.erethon.questsxl.common.doc.QLoadableDoc;
import de.erethon.questsxl.common.doc.QParamDoc;
import de.erethon.questsxl.common.script.QConfig;
import de.erethon.questsxl.common.script.QLocation;
import de.erethon.questsxl.component.action.QBaseAction;
import de.erethon.questsxl.error.FriendlyError;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashSet;
import java.util.Set;

@QLoadableDoc(
        value = "walk_mob",
        description = "Makes a mob walk to a location. This will temporarily override any AI goals the mob has.",
        shortExample = "walk_mob: x=~30; y=64; z=~-15;",
        longExample = {
                "walk_mob:",
                "  location:" +
                "    x: ~30",
                "    y: 64",
                "    z: ~-15",
                "  moveHome: true"
        }
)
public class WalkMobAction extends QBaseAction {

    /** A mob that has not arrived after five minutes never will. */
    private static final int MAX_CHECKS = 300;

    Aether aether = Aether.getInstance();
    CreatureManager creatureManager = aether.getCreatureManager();

    @QParamDoc(name = "tag" , description = "Tag the spawned mob with an ID to be able to reference it later")
    String tag = null;
    @QParamDoc(name = "location", description = "The QLocation to walk to", required = true)
    QLocation location = null;
    @QParamDoc(name = "moveHome", description = "Should the homing location be updated to the new location? Default: false", required = false)
    boolean moveHome = false;


    @Override
    public void playInternal(Quester quester) {
        if (!conditions(quester)) return;
        try {
            Set<AetherBaseMob> mobs = creatureManager.getTaggedMobs(tag);
            if (mobs == null) {
                throw new IllegalArgumentException("No mobs with tag " + tag + " found.");
            }
            for (AetherBaseMob mob : mobs) {
                if (quester instanceof de.erethon.questsxl.player.QPlayer player
                        && !QxlInstanceScope.canInteract(mob, player.getPlayer())) {
                    continue;
                }
                // Remove the random walk goal to prevent it from interfering
                Set<Goal> toRemove = new HashSet<>();
                for (WrappedGoal goal : mob.getGoalSelector().getAvailableGoals()) {
                    if (goal.getGoal() instanceof RandomStrollGoal || goal.getGoal() instanceof RandomSwimmingGoal) {
                        toRemove.add(goal.getGoal());
                        break;
                    }
                }
                toRemove.forEach(goal -> mob.getGoalSelector().removeGoal(goal));
                mob.getMoveControl().setWantedPosition(location.getX(quester.getLocation()), location.getY(quester.getLocation()), location.getZ(quester.getLocation()), 1);
                if (moveHome) {
                    BlockPos home = new BlockPos((int) location.getX(quester.getLocation()), (int) location.getY(quester.getLocation()), (int) location.getZ(quester.getLocation()));
                    mob.setHomeTo(home, 8);
                }
                // Check if mob reached destination
                new BukkitRunnable() {
                    private int checks;

                    @Override
                    public void run() {
                        if (mob.isRemoved() || !mob.isAlive()) {
                            cancel();
                            return;
                        }
                        double distance = mob.distanceToSqr(location.getX(quester.getLocation()), location.getY(quester.getLocation()), location.getZ(quester.getLocation()));
                        if (distance >= 4 && ++checks < MAX_CHECKS) {
                            mob.getMoveControl().setWantedPosition(location.getX(quester.getLocation()), location.getY(quester.getLocation()), location.getZ(quester.getLocation()), 1);
                            return;
                        }
                        // The one of the task. The action has a method of the same name that does nothing.
                        cancel();
                        // Re-add the random walk goal
                        toRemove.forEach(goal -> mob.getGoalSelector().addGoal(1, goal));
                        if (distance < 4) onFinish(quester);
                    }
                }.runTaskTimer(aether, 20, 20);
            }
        }
        catch (Exception e) {
            FriendlyError error = new FriendlyError(id,"Failed to walk mob", e.getMessage(), "Mob tag: " + tag).addStacktrace(e.getStackTrace());
            QuestsXL.get().addRuntimeError(error);
        }
        onFinish(quester);
    }


    @Override
    public void load(QConfig cfg) {
        super.load(cfg);
        tag = cfg.getString("tag", null);
        location = cfg.getQLocation("location");
        moveHome = cfg.getBoolean("moveHome", false);
        if (tag == null) {
            throw new IllegalArgumentException("Tag cannot be null.");
        }
    }
}
