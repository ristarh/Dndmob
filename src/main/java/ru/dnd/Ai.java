package ru.dnd;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Запрос к нейросети в фоне, чтобы игра не зависала. */
class Ai {
    record Msg(String role, String content) {}

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    static CompletableFuture<String> ask(Config c, String system, List<Msg> history) {
        boolean claude = c.provider.equalsIgnoreCase("anthropic");
        JsonArray messages = new JsonArray();
        if (!claude) messages.add(msg("system", system));
        for (Msg m : history) messages.add(msg(m.role(), m.content()));

        JsonObject body = new JsonObject();
        body.addProperty("model", c.model);
        body.addProperty("max_tokens", 600);
        body.add("messages", messages);
        if (claude) body.addProperty("system", system);

        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(c.url))
                .timeout(Duration.ofSeconds(180))
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        if (claude) {
            req.header("x-api-key", c.apiKey).header("anthropic-version", "2023-06-01");
        } else if (!c.apiKey.isBlank()) {
            req.header("authorization", "Bearer " + c.apiKey);
        }

        return HTTP.sendAsync(req.build(), HttpResponse.BodyHandlers.ofString()).thenApply(res -> {
            if (res.statusCode() != 200) throw new RuntimeException("HTTP " + res.statusCode() + ": " + res.body());
            JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
            if (!claude) {
                return json.getAsJsonArray("choices").get(0).getAsJsonObject()
                        .getAsJsonObject("message").get("content").getAsString();
            }
            StringBuilder text = new StringBuilder();
            for (JsonElement part : json.getAsJsonArray("content")) {
                JsonObject p = part.getAsJsonObject();
                if (p.get("type").getAsString().equals("text")) text.append(p.get("text").getAsString());
            }
            return text.toString();
        });
    }

    private static JsonObject msg(String role, String content) {
        JsonObject o = new JsonObject();
        o.addProperty("role", role);
        o.addProperty("content", content);
        return o;
    }
}
