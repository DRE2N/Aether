package de.erethon.aether.commands;

import de.erethon.aether.ai.tactics.Squad;
import de.erethon.aether.ai.tactics.Tactician;
import de.erethon.aether.ai.tactics.TacticsDebug;
import de.erethon.aether.ai.tactics.Technique;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.bedrock.command.ECommand;
import net.minecraft.core.BlockPos;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class TacticsCommand extends ECommand {

    private static final int CAMP_RANGE = 16;
    private static final int CAMP_HOME = 8;
    private static final int LIST_RANGE = 64;

    public TacticsCommand() {
        setCommand("ai");
        setMinArgs(0);
        setMaxArgs(2);
        setConsoleCommand(true);
        setPlayerCommand(true);
        setHelp("/aether ai - Show what mobs are up to. /aether ai camp - Turn the mobs around you into a camp. /aether ai plan <pincer|bait|volley|guard|regroup> - Start a plan. /aether ai skill <charge|pounce|net|war_cry|shields|frenzy> - Give them a special attack. /aether ai leader - Make the nearest one the leader. /aether ai list - List them.");
        setPermission("aether.debug");
    }

    @Override
    public void onExecute(String[] args, CommandSender sender) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (action.equals("list") || !(sender instanceof Player player)) {
            List<? extends Player> around = sender instanceof Player own ? List.of(own) : List.copyOf(Bukkit.getOnlinePlayers());
            around.stream().flatMap(near -> TacticsDebug.mobsNear(near.getLocation(), LIST_RANGE).stream()).distinct().forEach(mob ->
                    sender.sendMessage(String.format(Locale.ROOT, "%s at %.1f %.1f %.1f, health %.0f/%.0f: %s", mob.getData().getID(),
                            mob.getX(), mob.getY(), mob.getZ(), mob.getHealth(), mob.getMaxHealth(), String.join("; ", TacticsDebug.describe(mob)))));
            return;
        }
        if (action.equals("camp")) {
            Location center = player.getLocation();
            List<AetherBaseMob> mobs = TacticsDebug.mobsNear(center, CAMP_RANGE);
            Squad squad = new Squad(true);
            for (AetherBaseMob mob : mobs) {
                mob.setHomeTo(BlockPos.containing(center.getX(), center.getY(), center.getZ()), CAMP_HOME);
                squad.add(mob);
            }
            sender.sendMessage(mobs.size() + " mobs are a camp now.");
            return;
        }
        if (action.equals("plan") || action.equals("skill") || action.equals("leader")) {
            String name = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "";
            AetherBaseMob nearest = TacticsDebug.mobsNear(player.getLocation(), LIST_RANGE).stream().filter(mob -> mob.getSquad() != null)
                    .min(Comparator.comparingDouble(mob -> mob.getBukkitEntity().getLocation().distanceSquared(player.getLocation()))).orElse(null);
            if (nearest == null) {
                sender.sendMessage("There is no camp around.");
                return;
            }
            Tactician tactician = nearest.getSquad().tactician();
            switch (action) {
                case "plan" -> sender.sendMessage(tactician.force(name) ? "They try: " + name : "They cannot do that here.");
                case "leader" -> {
                    tactician.setLeader(nearest);
                    sender.sendMessage(nearest.getData().getID() + " is the leader now.");
                }
                default -> {
                    Technique technique = Arrays.stream(Technique.values()).filter(value -> value.id().equals(name)).findFirst().orElse(null);
                    tactician.setTechnique(technique);
                    sender.sendMessage("Special attack: " + (technique == null ? "none" : name));
                }
            }
            return;
        }
        sender.sendMessage(TacticsDebug.toggle(player) ? "Mobs show what they are up to." : "Mobs keep it to themselves again.");
    }
}
