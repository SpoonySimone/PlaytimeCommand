package me.spoony.playtimecommand;

import me.spoony.playtimecommand.commands.TopCommand;
import me.spoony.playtimecommand.utils.ConfigManager;
import me.spoony.playtimecommand.commands.RootCommand;
import me.spoony.playtimecommand.utils.PlayerCache;
import me.spoony.playtimecommand.utils.UpdateChecker;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public class PlaytimeCommand implements ModInitializer {

    private static final Logger LOGGER = LoggerFactory.getLogger("Playtime Command");
    public static ConfigManager configManager;
    public static ConfigManager.Config config;
    public static PlayerCache playerCache;

    @Override
    public void onInitialize() {
        long startTime = System.currentTimeMillis();

        LOGGER.info("[Playtime Command] Initialization started");

        Path dataDirectory = FabricLoader.getInstance().getConfigDir().resolve("PlaytimeCommand");

        try {
            configManager = new ConfigManager(dataDirectory);
            config = configManager.load();
        } catch (IOException e) {
            throw new RuntimeException("[Playtime Command] Failed to load configuration", e);
        }

        try {
            PlayerCache loadedCache = new PlayerCache(dataDirectory);
            loadedCache.load();
            playerCache = loadedCache;
        } catch (IOException e) {
            LOGGER.error("[Playtime Command] Failed to load player cache. Cache functionality will be unavailable.", e);
        }

        if (playerCache != null) {
            ServerLifecycleEvents.SERVER_STARTING.register(server -> {
                Path userCachePath = server.getServerDirectory().resolve("usercache.json");

                try {
                    if (playerCache.importUserCache(userCachePath)) {
                        playerCache.save();
                    }
                } catch (IOException e) {
                    LOGGER.error("[Playtime Command] Failed to import Minecraft user cache", e);
                }
            });

            ServerPlayerEvents.JOIN.register(player -> {
                // make sure leaderboard cached entry (offline) gets deleted
                TopCommand.invalidateOfflinePlayer(player.getUUID());

                String username = player.getScoreboardName();

                if (player.getUUID().equals(playerCache.getUUID(username))) {
                    return;
                }

                playerCache.recordPlayer(username, player.getUUID());

                try {
                    playerCache.save();
                } catch (IOException e) {
                    LOGGER.error("[Playtime Command] Failed to save player cache", e);
                }
            });
        }

        CommandRegistrationCallback.EVENT.register(RootCommand::register);
        ServerTickEvents.END_SERVER_TICK.register(server -> TopCommand.onServerTick());
        LOGGER.info("[Playtime Command] Registered command");

        CompletableFuture.runAsync(() -> {
            if (config.general.checkForUpdates) {
                UpdateChecker.checkUpdate(
                        msg -> LOGGER.warn("[Playtime Command] {}", msg),
                        msg -> LOGGER.error("[Playtime Command] {}", msg),
                        getCurrentVersion()
                );
            }
        }).thenRun(() ->
                LOGGER.info("[Playtime Command] Mod startup completed in {}ms", System.currentTimeMillis() - startTime)
        );

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            LOGGER.info("[Playtime Command] Shutting down");
        });
    }

    public static String getCurrentVersion() {
        try {
            return FabricLoader.getInstance()
                    .getModContainer("playtimecommand")
                    .map(container -> container.getMetadata().getVersion().getFriendlyString())
                    .orElse("unknown");
        } catch (Exception e) {
            LOGGER.warn("[Playtime Command] Could not load current version from Fabric loader, using fallback", e);
            return "unknown";
        }
    }
}