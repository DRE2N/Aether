package de.erethon.aether.commands;

import de.erethon.aether.Aether;
import de.erethon.aether.creature.AetherBaseMob;
import de.erethon.aether.creature.NPCData;
import de.erethon.aether.qxl.QxlInstanceScope;
import de.erethon.bedrock.chat.MessageUtil;
import de.erethon.bedrock.command.ECommand;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class SpawnCommand extends ECommand {

    public SpawnCommand() {
        setCommand("spawn");
        setAliases("s");
        setMinArgs(0);
        setMaxArgs(7);
        setPlayerCommand(true);
        setConsoleCommand(true);
        setHelp("Help.");
        setPermission("mxl.spawn");
    }
    @Override
    public void onExecute(String[] args, CommandSender commandSender) {
        if (args[1] == null) {
            MessageUtil.sendMessage(commandSender, "&cBitte gebe einen NPC an.");
            return;
        }
        NPCData npcData = Aether.getInstance().getCreatureManager().getByID(args[1]);
        if (npcData == null) {
            MessageUtil.sendMessage(commandSender, "&cDer NPC " + args[1] + " &cexistiert nicht.");
            return;
        }

        Location location = null;
        int amount = 0;
        if (args.length > 2 && args[2] != null) {
            amount = Integer.parseInt(args[2]);
        }
        if (args.length > 3) {
            if (args.length < 7) {
                MessageUtil.sendMessage(commandSender, "&cBitte gebe alle Parameter an. /ae s <mob> <amount> <world> <x> <y> <z>");
                return;
            }
            World world = Bukkit.getWorld(args[3]);
            if (world == null) {
                MessageUtil.sendMessage(commandSender, "&cDie Welt " + args[3] + " &cexistiert nicht.");
                return;
            }
            // Whole numbers mean the middle of the block
            location = new Location(world, coordinate(args[4]), Double.parseDouble(args[5]), coordinate(args[6]),
                    args.length > 7 ? Float.parseFloat(args[7]) : 0, 0);
        }
        Player player = commandSender instanceof Player sender ? sender : null;
        if (location == null) {
            if (player == null) {
                MessageUtil.sendMessage(commandSender, "&cBitte gebe alle Parameter an. /ae s <mob> <amount> <world> <x> <y> <z> [yaw]");
                return;
            }
            location = player.getLocation();
        } else {
            location.getChunk(); // Loads the chunk, entities cannot be added to an unloaded one
        }
        for (int i = 0; i <= amount; i++) {
            try {
                Class<? extends AetherBaseMob> toSpawn = npcData.getEntityClass();
                AetherBaseMob activeNPC = toSpawn.getConstructor(NPCData.class, World.class).newInstance(npcData, location.getWorld());
                activeNPC.setPos(location.getX(), location.getY(), location.getZ());
                activeNPC.setYRot(location.getYaw());
                activeNPC.setYHeadRot(location.getYaw());
                if (player != null) activeNPC.setInstanceScope(QxlInstanceScope.getPlayerScopeAt(player, location));
                activeNPC.addToWorld();
                MessageUtil.sendMessage(commandSender, "&aNPC " + npcData.getID() + " gespawnt. BaseClass: " + activeNPC.getClass().getSimpleName());
            } catch (Exception e) {
                MessageUtil.sendMessage(commandSender, "&cFehler beim Spawnen des NPCs: " + e.getMessage());
                Aether.log("Error while spawning NPC " + npcData.getID() + " for " + commandSender.getName());
                e.printStackTrace();
            }
        }
    }

    private static double coordinate(String value) {
        double parsed = Double.parseDouble(value);
        return value.contains(".") ? parsed : parsed + 0.5;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, String[] args) {
        // Copied from QXL Dialogues because I have no idea how this works
        if (args.length == 2) {
            List<String> completes = new ArrayList<>();
            for (NPCData dialogue : Aether.getInstance().getCreatureManager().getCreatures()) {
                if (dialogue.getID().toLowerCase().startsWith(args[1].toLowerCase())) {
                    completes.add(dialogue.getID());
                }
            }
            return completes;
        }
        return null;
    }



}
