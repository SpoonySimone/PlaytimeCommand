package me.spoony.playtimecommand.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public class PlayerCache {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Type PLAYER_MAP_TYPE = new TypeToken<TreeMap<String, UUID>>() {}.getType();

    private final Path databasePath;

    private TreeMap<String, UUID> players = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

    public PlayerCache(Path dataDirectory) {
        databasePath = dataDirectory.resolve("players.json");
    }

    public void load() throws IOException {
        if (!Files.exists(databasePath)) {
            save();
            return;
        }

        try (Reader reader = Files.newBufferedReader(databasePath, StandardCharsets.UTF_8)) {
            TreeMap<String, UUID> loadedPlayers = GSON.fromJson(reader, PLAYER_MAP_TYPE);

            if (loadedPlayers != null) {
                players = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                players.putAll(loadedPlayers);
            }
        } catch (JsonParseException e) {
            throw new IOException("Could not parse player database: " + databasePath, e);
        }
    }

    public void save() throws IOException {
        Files.createDirectories(databasePath.getParent());
        Path temporaryPath = databasePath.resolveSibling(databasePath.getFileName() + ".tmp");

        try {
            try (Writer writer = Files.newBufferedWriter(temporaryPath, StandardCharsets.UTF_8)) {
                GSON.toJson(players, PLAYER_MAP_TYPE, writer);
            }

            try {
                Files.move(
                        temporaryPath,
                        databasePath,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(
                        temporaryPath,
                        databasePath,
                        StandardCopyOption.REPLACE_EXISTING
                );
            }
        } finally {
            Files.deleteIfExists(temporaryPath);
        }
    }

    public boolean recordPlayer(String username, UUID uuid) {
        if (username == null || uuid == null) {
            return false;
        }

        boolean removedOldEntry = players.entrySet().removeIf(entry ->
                !entry.getKey().equals(username) && (uuid.equals(entry.getValue()) || entry.getKey().equalsIgnoreCase(username)));

        UUID oldUUID = players.put(username, uuid);

        return removedOldEntry || !uuid.equals(oldUUID);
    }

    public UUID getUUID(String username) {
        if (username == null) {
            return null;
        }

        return players.get(username);
    }

    public String getName(String username) {
        if (username == null) {
            return null;
        }

        String cachedUsername = players.ceilingKey(username);

        if (cachedUsername != null && cachedUsername.equalsIgnoreCase(username)) {
            return cachedUsername;
        } else {
            return null;
        }
    }

    public Map<String, UUID> getPlayers() {
        return new TreeMap<>(players);
    }

    public boolean importUserCache(Path userCachePath) throws IOException {
        if (userCachePath == null || !Files.isRegularFile(userCachePath)) {
            return false;
        }

        boolean changed = false;

        try (Reader fileReader = Files.newBufferedReader(userCachePath, StandardCharsets.UTF_8);
             JsonReader reader = new JsonReader(fileReader)) {

            reader.beginArray();

            while (reader.hasNext()) {
                String username = null;
                UUID uuid = null;

                reader.beginObject();

                while (reader.hasNext()) {
                    String property = reader.nextName();

                    switch (property) {
                        case "name":
                            username = readString(reader);
                            break;

                        case "uuid":
                            uuid = parseUUID(readString(reader));
                            break;

                        default:
                            reader.skipValue();
                            break;
                    }
                }

                reader.endObject();

                if (recordPlayer(username, uuid)) {
                    changed = true;
                }
            }

            reader.endArray();
        }

        return changed;
    }

    private static String readString(JsonReader reader) throws IOException {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull();
            return null;
        }

        return reader.nextString();
    }

    private static UUID parseUUID(String uuid) {
        if (uuid == null || uuid.isBlank()) {
            return null;
        }

        if (uuid.length() == 32) {
            uuid = uuid.substring(0, 8) + "-"
                    + uuid.substring(8, 12) + "-"
                    + uuid.substring(12, 16) + "-"
                    + uuid.substring(16, 20) + "-"
                    + uuid.substring(20);
        }

        try {
            return UUID.fromString(uuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}