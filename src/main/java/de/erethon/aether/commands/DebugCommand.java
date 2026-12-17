package de.erethon.aether.commands;

import de.erethon.aether.Aether;
import de.erethon.bedrock.command.ECommand;
import org.bukkit.command.CommandSender;

public class DebugCommand extends ECommand {

    public DebugCommand() {
        setCommand("debug");
        setAliases("d");
        setMinArgs(0);
        setMaxArgs(1);
        setConsoleCommand(true);
        setPlayerCommand(true);
        setHelp("Help.");
        setPermission("aether.debug");
    }

    @Override
    public void onExecute(String[] strings, CommandSender commandSender) {
        if (strings.length > 1 && strings[1].equalsIgnoreCase("perception")) {
            commandSender.sendMessage(de.erethon.aether.ai.goals.CombatPerception.statistics());
            for (var world : org.bukkit.Bukkit.getWorlds()) {
                var level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();
                commandSender.sendMessage(level.movementWorkers.statistics());
            }
            return;
        }
        Aether.AETHER_DEBUG_MODE = !Aether.AETHER_DEBUG_MODE;
        commandSender.sendMessage("Debug mode: " + (Aether.AETHER_DEBUG_MODE ? "enabled" : "disabled"));
    }
}
