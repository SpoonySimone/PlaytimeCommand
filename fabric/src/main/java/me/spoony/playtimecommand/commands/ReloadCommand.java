package me.spoony.playtimecommand.commands;

import com.mojang.brigadier.context.CommandContext;
import me.spoony.playtimecommand.PlaytimeCommand;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.io.IOException;

public class ReloadCommand {

    public static int execute(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();

        try {
            PlaytimeCommand.config = PlaytimeCommand.configManager.load();
            TopCommand.invalidateLeaderboardCache();

            source.sendSuccess(() -> Component.literal("Configuration reloaded successfully!").withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN)), false);

            return 1;
        } catch (IOException e) {
            source.sendFailure(Component.literal("Failed to reload configuration: " + e.getMessage()).withStyle(Style.EMPTY.withColor(ChatFormatting.RED)));

            return 0;
        }
    }
}