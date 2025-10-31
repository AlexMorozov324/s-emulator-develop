package ui.http;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

public final class ApiClient {
    private static volatile ApiClient INSTANCE;
    private final HttpClient http;
    private final String baseUrl;
    private volatile String token; 

    private ApiClient(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length()-1) : baseUrl;
        this.http = HttpClient.newHttpClient();
    }

    public static void init(String baseUrl) {
        INSTANCE = new ApiClient(baseUrl);
    }

    public static ApiClient get() {
        if (INSTANCE == null) throw new IllegalStateException("ApiClient not initialized");
        return INSTANCE;
    }

    public void setToken(String token) { this.token = token; }

    public String get(String path) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .GET();
        if (token != null && !token.isBlank()) {
            b.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> resp = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() >= 400) throw new RuntimeException(resp.body());
        return resp.body();
    }

    public String postJson(String path, String json) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8));
        if (token != null && !token.isBlank()) {
            b.header("Authorization", "Bearer " + token);
        }
        HttpResponse<String> resp = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() >= 400) throw new RuntimeException(resp.body());
        return resp.body();
    }
}
