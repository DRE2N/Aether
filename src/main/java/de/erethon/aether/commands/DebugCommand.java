package de.erethon.aether.commands;

import de.erethon.aether.Aether;
import de.erethon.bedrock.command.ECommand;
import org.bukkit.command.CommandSender;

public class DebugCommand extends ECommand {

    public DebugCommand() {
        setCommand("debug");
        setAliases("d");
        setMinArgs(0);
        setMaxArgs(2);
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
        if (strings.length > 2 && strings[1].equalsIgnoreCase("boss")) {
            rehearse(strings[2], commandSender);
            return;
        }
        Aether.AETHER_DEBUG_MODE = !Aether.AETHER_DEBUG_MODE;
        commandSender.sendMessage("Debug mode: " + (Aether.AETHER_DEBUG_MODE ? "enabled" : "disabled"));
    }

    /** Lets all bosses skip to a part of their fight or begin a move, so that nobody has to fight their way there. */
    private static void rehearse(String part, CommandSender sender) {
        for (var world : org.bukkit.Bukkit.getWorlds()) {
            for (var entity : world.getLivingEntities()) {
                if (!(((org.bukkit.craftbukkit.entity.CraftEntity) entity).getHandle() instanceof de.erethon.aether.creature.boss.ActionBoss boss)) continue;
                sender.sendMessage(entity.getName() + (boss.rehearse(part) ? " begins " : " does not know ") + part);
            }
        }
    }
}
