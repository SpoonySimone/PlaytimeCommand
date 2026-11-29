package me.spoony.playtimecommand;

import me.spoony.playtimecommand.utils.ConfigManager;
import me.spoony.playtimecommand.commands.RootCommand;
import me.spoony.playtimecommand.utils.UpdateChecker;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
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

    @Override
    public void onInitialize() {
        long startTime = System.currentTimeMillis();

        LOGGER.info("[Playtime Command] Initialization started");

        Path dataDirectory = FabricLoader.getInstance().getConfigDir().resolve("playtimecommand");

        try {
            configManager = new ConfigManager(dataDirectory);
            config = configManager.load();
        } catch (IOException e) {
            throw new RuntimeException("[Playtime Command] Failed to load configuration", e);
        }

        CommandRegistrationCallback.EVENT.register(RootCommand::register);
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