
package me.spoony.playtimecommand.utils;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.Constructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class ConfigManager {

    public static class Config {
        public General general = new General();
        public Leaderboard leaderboard = new Leaderboard();

        public static class General {
            public boolean checkForUpdates = true;
            public boolean lookupMojangApi = true;
            public boolean compactMode = false;
        }

        public static class Leaderboard {
            public int playersPerPage = 10;
            public boolean leaderboardCompactMode  = true;
            public boolean includeOfflinePlayers = true;
            public long cacheDuration = 2000;
        }
    }

    private final Path configPath;

    public ConfigManager(Path dataDirectory) {
        configPath = dataDirectory.resolve("config.yml");
    }

    public Config load() throws IOException {
        Files.createDirectories(configPath.getParent());

        if (!Files.exists(configPath)) {
            try (InputStream input = ConfigManager.class.getResourceAsStream("/config.yml")) {
                if (input == null) {
                    throw new IOException("Default configuration file is missing from the mod JAR. Please open an issue on Github");
                }
                Files.copy(input, configPath);
            }
        }

        LoaderOptions loaderOptions = new LoaderOptions();
        loaderOptions.setAllowDuplicateKeys(false);

        Yaml yaml = new Yaml(new Constructor(Config.class, loaderOptions));

        try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
            Config config = yaml.load(reader);

            return config != null ? config : new Config();
        } catch (YAMLException e) {
            throw new IOException("Could not parse configuration file: " + configPath, e);
        }
    }
}