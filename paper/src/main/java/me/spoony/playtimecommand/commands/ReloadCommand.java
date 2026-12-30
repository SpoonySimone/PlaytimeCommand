package me.spoony.playtimecommand.commands;

import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.spoony.playtimecommand.PlaytimeCommandPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;

import java.io.IOException;

public class ReloadCommand {

    public static int execute(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();

        try {
            PlaytimeCommandPlugin.config = PlaytimeCommandPlugin.configManager.load();
            TopCommand.invalidateLeaderboardCache();

            sender.sendMessage(Component.text("Configuration reloaded successfully!").color(NamedTextColor.GREEN));
            return 1;
        } catch (IOException e) {
            sender.sendMessage(Component.text("Failed to reload configuration: " + e.getMessage()).color(NamedTextColor.RED));
            return 0;
        }
    }
}