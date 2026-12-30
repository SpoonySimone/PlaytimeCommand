package me.spoony.playtimecommand.commands;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.spoony.playtimecommand.PlaytimeCommandPlugin;
import me.spoony.playtimecommand.utils.MojangApi;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.UUID;

import static me.spoony.playtimecommand.PlaytimeCommandPlugin.config;
import static me.spoony.playtimecommand.utils.FormatPlaytime.formatPlaytime;

public class RootCommand {

    private static final SuggestionProvider<CommandSourceStack> ONLINE_PLAYERS = (context, builder) -> {
        CommandSender sender = context.getSource().getSender();

        sender.getServer().getOnlinePlayers()
                .stream()
                .map(Player::getName)
                .forEach(builder::suggest);

        // TODO: revert this (check 30/12 commit) when dropping 26.2 support
        // suggest a fake --reload player (which is a non-registered command)
        if (sender instanceof ConsoleCommandSender || sender.isOp()) {
            builder.suggest("--reload");
        }

        return builder.buildFuture();
    };

    public static void register(Commands registrar) {
        registrar.register(
                Commands.literal("playtime")
                        .executes(RootCommand::execute)
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests(ONLINE_PLAYERS)
                                .executes(RootCommand::executeOtherPlayer))
                        .then(Commands.literal("--top")
                                .executes(TopCommand::execute)
                                .then(Commands.argument("page", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1))
                                        .executes(TopCommand::execute)))
                        .then(Commands.literal("--about")
                                .executes(AboutCommand::execute))
                        .then(Commands.literal("--help")
                                .executes(HelpCommand::execute))
                        .build(),
                "See your playtime or other players' playtime"
        );
    }

    private static int execute(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();

        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Please specify a player: /playtime <player>").color(NamedTextColor.RED));
            return 0;
        }

        int playtimeTicks = player.getStatistic(Statistic.PLAY_ONE_MINUTE);
        String playerName = player.getName();

        return printPlaytime(playerName, playtimeTicks, sender, true);
    }

    private static int executeOtherPlayer(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();

        try {
            String playerName = StringArgumentType.getString(context, "player");

            // intercept fake --reload player
            if (playerName.equalsIgnoreCase("--reload")) {
                if (!(sender instanceof ConsoleCommandSender) && !sender.isOp()) {
                    sender.sendMessage(Component.text("You don't have permission to do that!").color(NamedTextColor.RED));
                    return 0;
                }

                return ReloadCommand.execute(context);
            }

            if (PlaytimeCommandPlugin.playerCache == null) {
                sender.sendMessage(Component.text("Player cache is unavailable!").color(NamedTextColor.RED));
                return 0;
            }

            UUID targetPlayerUUID = PlaytimeCommandPlugin.playerCache.getUUID(playerName);

            if (targetPlayerUUID == null) {
                if (config.general.lookupMojangApi) {
                    lookupMojangApi(playerName, sender);
                    return 1;
                }

                sender.sendMessage(Component.text("Player '" + playerName + "' not found!").color(NamedTextColor.RED));
                return 0;
            }

            String targetPlayerName = PlaytimeCommandPlugin.playerCache.getName(playerName);

            return getPlayerPlaytime(targetPlayerName, targetPlayerUUID, sender);
        } catch (Exception e) {
            sender.sendMessage(Component.text("An error occurred while executing the command!").color(NamedTextColor.RED));
            return 0;
        }
    }

    private static void lookupMojangApi(String playerName, CommandSender sender) {
        MojangApi.lookupPlayer(playerName).whenComplete((profile, error) -> {
            PlaytimeCommandPlugin plugin = PlaytimeCommandPlugin.getInstance();

            Bukkit.getScheduler().runTask(plugin, () -> {
                if (error != null) {
                    plugin.getLogger().warning("Mojang API lookup failed for '" + playerName + "': " + error.getMessage());
                    sender.sendMessage(Component.text("Could not look up player. Please try again later.").color(NamedTextColor.RED));
                    return;
                }

                if (profile == null) {
                    sender.sendMessage(Component.text("Player '" + playerName + "' not found!").color(NamedTextColor.RED));
                    return;
                }

                if (PlaytimeCommandPlugin.playerCache.recordPlayer(profile.name(), profile.uuid())) {
                    try {
                        PlaytimeCommandPlugin.playerCache.save();
                    } catch (IOException e) {
                        plugin.getLogger().severe("Failed to save player cache: " + e.getMessage());
                    }
                }

                getPlayerPlaytime(profile.name(), profile.uuid(), sender);
            });
        });
    }

    private static int getPlayerPlaytime(String playerName, UUID playerUUID, CommandSender sender) {
        try {
            OfflinePlayer targetPlayer = sender.getServer().getOfflinePlayer(playerUUID);
            int playtimeTicks = targetPlayer.getStatistic(Statistic.PLAY_ONE_MINUTE);

            boolean isSelf = sender instanceof Player selfPlayer && selfPlayer.getUniqueId().equals(playerUUID);

            return printPlaytime(playerName, playtimeTicks, sender, isSelf);
        } catch (Exception e) {
            PlaytimeCommandPlugin.getInstance().getLogger().warning("Failed to retrieve playtime for '" + playerName + "': " + e.getMessage());
            sender.sendMessage(Component.text("An error occurred while retrieving playtime!").color(NamedTextColor.RED));
            return 0;
        }
    }

    private static int printPlaytime(String playerName, int playtimeTicks, CommandSender source, boolean isSelf) {
        String formattedTime = formatPlaytime(playtimeTicks, config.general.compactMode);

        Component message = Component.text()
                .append(Component.text(isSelf ? "Your playtime is " : playerName + "'s playtime is ")
                        .color(NamedTextColor.GOLD))
                .append(Component.text(formattedTime)
                        .color(NamedTextColor.GOLD)
                        .decorate(TextDecoration.BOLD))
                .build();

        source.sendMessage(message);
        return 1;
    }
}