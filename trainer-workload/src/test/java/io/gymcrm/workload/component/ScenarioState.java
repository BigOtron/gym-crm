package io.gymcrm.workload.component;

import io.cucumber.spring.ScenarioScope;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What one scenario has done so far, shared by its step classes; a new instance for every scenario.
 * <p>
 * The features name trainers by username ("Anna.Lee"). MongoDB keeps its documents across scenarios, so each
 * scenario stores them under a username of its own (Anna.Lee-1a2b3c4d) and doesn't see earlier scenarios'
 * data.
 */
@Component
@ScenarioScope
public class ScenarioState {

    /** One answer of the REST API. */
    public record Response(int status, JsonNode body) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final String suffix = "-" + UUID.randomUUID().toString().substring(0, 8);
    private final Map<String, String> usernames = new HashMap<>();
    private final HttpClient http = HttpClient.newHttpClient();
    private final String baseUrl;
    private Response response;

    public ScenarioState(@Value("${local.server.port}") int port) {
        this.baseUrl = "http://localhost:" + port;
    }

    /** The username this scenario really uses for the one in the feature. */
    public String username(String name) {
        return usernames.computeIfAbsent(name, key -> key + suffix);
    }

    /** GET on the service's REST API; {@code authorization} is the whole header value, or null for none. */
    public Response get(String path, String authorization) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(10));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        try {
            HttpResponse<String> answer = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            response = new Response(answer.statusCode(),
                    answer.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(answer.body()));
            return response;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    public Response response() {
        assertThat(response).as("no request was sent yet").isNotNull();
        return response;
    }
}
