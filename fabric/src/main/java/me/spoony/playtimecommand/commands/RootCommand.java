package me.spoony.playtimecommand.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import me.spoony.playtimecommand.PlaytimeCommand;
import me.spoony.playtimecommand.utils.MojangApi;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stats;
import net.minecraft.ChatFormatting;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

import static me.spoony.playtimecommand.PlaytimeCommand.config;
import static me.spoony.playtimecommand.utils.FormatPlaytime.formatPlaytime;

public class RootCommand {
    private static final Logger LOGGER = LoggerFactory.getLogger("Playtime Command");

    // only suggest online players
    private static final SuggestionProvider<CommandSourceStack> ONLINE_PLAYERS = SuggestionProviders.serverOnly(
            (server, context, builder) -> {
                // suggest a fake --reload player (which is a non-registered command)
                if (context.getSource().permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
                    builder.suggest("--reload");
                }

                return SuggestionContext.suggest(server.getPlayerNames(), builder);
            }
    );

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
                                net.minecraft.commands.CommandBuildContext registryAccess,
                                Commands.CommandSelection environment) {
        dispatcher.register(Commands.literal("playtime")
                .executes(RootCommand::execute)
                .then(Commands.argument("player", StringArgument.word())
                        .suggests(ONLINE_PLAYERS)
                        .executes(RootCommand::executeOtherPlayer))
                .then(Commands.literal("--top")
                        .executes(TopCommand::execute)
                        .then(Commands.argument("page", IntegerArgument.integer(1))
                                .executes(TopCommand::execute)))
                .then(Commands.literal("--about")
                        .executes(AboutCommand::execute))
                .then(Commands.literal("--help")
                        .executes(HelpCommand::execute)));
    }

    private static int execute(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();

        // ask for username if console
        if (!source.isPlayer()) {
            source.sendFailure(Component.literal("Please specify a player: /playtime <player>"));
            return 0;
        }

        try {
            ServerPlayer player = source.getPlayerOrException();
            int playtimeTicks = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
            String playerName = player.getScoreboardName();

            return printPlaytime(playerName, playtimeTicks , source, true);
        } catch (Exception e) {
            source.sendFailure(Component.literal("An error occurred while executing the command!"));
            return 0;
        }
    }

    private static int executeOtherPlayer(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();

        try {
            String playerName = StringArgument.getString(context, "player");

            // intercept fake --reload player
            if (playerName.equalsIgnoreCase("--reload")) {
                if (!source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
                    source.sendFailure(Component.literal("You don't have permission to do that!"));
                    return 0;
                }

                return ReloadCommand.execute(context);
            }

            if (PlaytimeCommand.playerCache == null) {
                source.sendFailure(Component.literal("Player cache is unavailable!"));
                return 0;
            }

            UUID targetPlayerUUID = PlaytimeCommand.playerCache.getUUID(playerName);

            if (targetPlayerUUID == null) {
                if (config.general.lookupMojangApi) {
                    lookupMojangApi(playerName, source);
                    return 1;
                }

                source.sendFailure(Component.literal("Player '" + playerName + "' not found!"));
                return 0;
            }

            String targetPlayerName = PlaytimeCommand.playerCache.getName(playerName);

            return getPlayerPlaytime(targetPlayerName, targetPlayerUUID, source);
        } catch (Exception e) {
            source.sendFailure(Component.literal("An error occurred while executing the command!"));
            return 0;
        }
    }

    private static void lookupMojangApi(String playerName, CommandSourceStack source) {
        MojangApi.lookupPlayer(playerName).whenComplete((profile, error) -> {
            source.getServer().execute(() -> {
                if (error != null) {
                    LOGGER.error("[Playtime Command] Mojang API lookup failed for '{}'", playerName, error);
                    source.sendFailure(Component.literal("Could not look up player. Please try again later."));
                    return;
                }

                if (profile == null) {
                    source.sendFailure(Component.literal("Player '" + playerName + "' not found!"));
                    return;
                }

                if (PlaytimeCommand.playerCache.recordPlayer(profile.name(), profile.uuid())) {
                    try {
                        PlaytimeCommand.playerCache.save();
                    } catch (IOException e) {
                        LOGGER.error("[Playtime Command] Failed to save player cache", e);
                    }
                }

                getPlayerPlaytime(profile.name(), profile.uuid(), source);
            });
        });
    }

    private static int getPlayerPlaytime(String playerName, UUID playerUUID, CommandSourceStack source) {
        try {
            int playtimeTicks;
            String targetPlayerName = playerName;

            ServerPlayer targetPlayer = source.getServer().getPlayerList().getPlayer(playerUUID);

            if (targetPlayer != null) {
                playtimeTicks = targetPlayer.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
                targetPlayerName = targetPlayer.getScoreboardName();
            } else {
                Path statsPath = source.getServer().getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(playerUUID + ".json");

                ServerStatsCounter statsFile = new ServerStatsCounter(source.getServer(), statsPath);
                playtimeTicks = statsFile.getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
            }

            boolean isSelf = source.getPlayer() != null && source.getPlayer().getUUID().equals(playerUUID);

            return printPlaytime(targetPlayerName, playtimeTicks, source, isSelf);
        } catch (Exception e) {
            LOGGER.error("[Playtime Command] Failed to retrieve playtime for '{}'", playerName, e);
            source.sendFailure(Component.literal("An error occurred while retrieving player playtime!"));
            return 0;
        }
    }

    private static int printPlaytime(String playerName, int playtimeTicks, CommandSourceStack source, boolean isSelf) {
        String formattedTime = formatPlaytime(playtimeTicks, config.general.compactMode);

        Component message = Component.empty()
                .append(Component.literal(isSelf ? "Your playtime is " : playerName + "'s playtime is ")
                        .withStyle(ChatFormatting.GOLD))
                .append(Component.literal(formattedTime).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));

        source.sendSuccess(() -> message, false);
        return 1;
    }
}