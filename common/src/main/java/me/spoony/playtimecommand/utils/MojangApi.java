package me.spoony.playtimecommand.utils;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class MojangApi {

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public static CompletableFuture<PlayerProfile> lookupPlayer(String username) {
        // check before contacting in order to remove bedrock names
        if (!username.matches("[A-Za-z0-9_]{1,16}")) {
            return CompletableFuture.completedFuture(null);
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://api.minecraftservices.com/minecraft/profile/lookup/name/" + URLEncoder.encode(username, StandardCharsets.UTF_8)))
                .timeout(Duration.ofSeconds(3))
                .header("Accept", "application/json")
                .GET()
                .build();

        return HTTP_CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 404) {
                        return null;
                    }

                    if (response.statusCode() != 200) {
                        throw new IllegalStateException("Mojang API returned HTTP " + response.statusCode());
                    }

                    JsonObject profile = JsonParser.parseString(response.body()).getAsJsonObject();

                    String name = profile.get("name").getAsString();
                    String id = profile.get("id").getAsString();

                    if (id.length() == 32) {
                        id = id.substring(0, 8) + "-"
                                + id.substring(8, 12) + "-"
                                + id.substring(12, 16) + "-"
                                + id.substring(16, 20) + "-"
                                + id.substring(20);
                    }

                    return new PlayerProfile(name, UUID.fromString(id));
                });
    }

    public record PlayerProfile(String name, UUID uuid) {}
}