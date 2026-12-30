package me.spoony.playtimecommand;

import io.papermc.paper.plugin.lifecycle.event.LifecycleEventManager;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import me.spoony.playtimecommand.commands.TopCommand;
import me.spoony.playtimecommand.utils.ConfigManager;
import me.spoony.playtimecommand.commands.RootCommand;
import me.spoony.playtimecommand.utils.PlayerCache;
import me.spoony.playtimecommand.utils.UpdateChecker;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public class PlaytimeCommandPlugin extends JavaPlugin implements Listener {

    private static PlaytimeCommandPlugin instance;
    public static ConfigManager configManager;
    public static ConfigManager.Config config;
    public static PlayerCache playerCache;

    @Override
    public void onEnable() {
        long startTime = System.currentTimeMillis();
        instance = this;

        getLogger().info("Initialization started");

        Path dataDirectory = getDataFolder().toPath();

        try {
            configManager = new ConfigManager(dataDirectory);
            config = configManager.load();
        } catch (IOException e) {
            getLogger().severe("Failed to load configuration: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        try {
            PlayerCache loadedCache = new PlayerCache(dataDirectory);
            loadedCache.load();
            playerCache = loadedCache;
        } catch (IOException e) {
            getLogger().severe("Failed to load player cache: " + e.getMessage());
        }

        if (playerCache != null) {
            Path userCachePath = getServer().getLevelDirectory().getParent().resolve("usercache.json");

            try {
                if (playerCache.importUserCache(userCachePath)) {
                    playerCache.save();
                }
            } catch (IOException e) {
                getLogger().severe("Failed to import Minecraft user cache: " + e.getMessage());
            }

            getServer().getPluginManager().registerEvents(this, this);
        }

        LifecycleEventManager<Plugin> manager = this.getLifecycleManager();
        manager.registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            RootCommand.register(event.registrar());
            getLogger().info("Registered command");
        });

        CompletableFuture.runAsync(() -> {
            if (config.general.checkForUpdates) {
                UpdateChecker.checkUpdate(
                        getLogger()::warning,
                        getLogger()::severe,
                        getPluginMeta().getVersion()
                );
            }
        }).thenRun(() ->
                getLogger().info("Plugin startup completed in " + (System.currentTimeMillis() - startTime) + "ms")
        );
    }

    @Override
    public void onDisable() {
        getLogger().info("Shutting down");
    }

    public static PlaytimeCommandPlugin getInstance() {
        return instance;
    }

    public static String getCurrentVersion() {
        if (instance == null) return "unknown";
        return instance.getPluginMeta().getVersion();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        // make sure leaderboard cached entry (offline) gets deleted
        TopCommand.invalidateOfflinePlayer(event.getPlayer().getUniqueId());

        String username = event.getPlayer().getName();

        if (event.getPlayer().getUniqueId().equals(playerCache.getUUID(username))) {
            return;
        }

        playerCache.recordPlayer(username, event.getPlayer().getUniqueId());

        try {
            playerCache.save();
        } catch (IOException e) {
            getLogger().severe("Failed to save player cache: " + e.getMessage());
        }
    }
}