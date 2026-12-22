package co.tensorai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.openai.core.JsonValue;
import com.openai.core.http.StreamResponse;
import com.openai.errors.UnauthorizedException;
import com.openai.models.Reasoning;
import com.openai.models.ReasoningEffort;
import com.openai.models.chat.completions.ChatCompletionChunk;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.responses.FunctionTool;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseOutputItem;
import com.openai.models.responses.ResponseStreamEvent;
import com.openai.models.responses.WebSearchTool;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** These tests talk to ../tensorai-test-server, which must be running. */
class TensorAITest {
    static final String SERVER = System.getenv().getOrDefault("TEST_SERVER", "http://127.0.0.1:8787");
    static final String ANSWER = "Hello from TensorAI";
    static final String MODEL = "qwen3.5-9b";
    static final Map<String, String> SETTINGS = Map.of("TENSORAI_API_KEY", "test-key", "TENSORAI_BASE_URL", SERVER + "/v1");

    public static class City {
        public String city;
        public int population;
    }

    final TensorAI client = new TensorAI(SETTINGS, options -> {});

    static ResponseCreateParams.Builder ask(String input) {
        return ResponseCreateParams.builder().model(MODEL).input(input);
    }

    static ChatCompletionCreateParams chat() {
        return ChatCompletionCreateParams.builder().model(MODEL).addUserMessage("Hello").build();
    }

    static ResponseOutputItem item(Response response, int index) {
        return response.output().orElseThrow().get(index);
    }

    @Test
    void answer() {
        assertEquals(ANSWER, TensorAI.outputText(client.responses().create(ask("Hello").build())));
    }

    @Test
    void sendsOnlyOurSettings() throws Exception {
        client.responses().create(ask("Hello").build());
        HttpRequest request = HttpRequest.newBuilder(URI.create(SERVER + "/_last")).build();
        String last = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).body();
        assertTrue(last.contains("\"path\":\"/v1/responses\""), last);
        assertTrue(last.contains("\"authorization\":\"Bearer test-key\""), last);
        assertTrue(last.contains("\"user-agent\":\"tensorai-java/" + TensorAI.VERSION + "\""), last);
    }

    @Test
    void stream() {
        try (StreamResponse<ResponseStreamEvent> events = client.responses().createStreaming(ask("Hello").build())) {
            String text = events.stream()
                    .flatMap(event -> event.outputTextDelta().stream())
                    .flatMap(event -> event.delta().stream())
                    .collect(Collectors.joining());
            assertEquals(ANSWER, text);
        }
    }

    @Test
    void thinking() {
        Reasoning high = Reasoning.builder().effort(ReasoningEffort.HIGH).build();
        Response response = client.responses().create(ask("Hello").reasoning(high).build());
        assertTrue(item(response, 0).isReasoning());
        assertEquals(ANSWER, TensorAI.outputText(response));
    }

    @Test
    void functionCall() {
        FunctionTool weather = FunctionTool.builder()
                .name("get_weather")
                .strict(true)
                .parameters(FunctionTool.Parameters.builder()
                        .putAdditionalProperty("type", JsonValue.from("object"))
                        .putAdditionalProperty("properties", JsonValue.from(Map.of("city", Map.of("type", "string"))))
                        .putAdditionalProperty("required", JsonValue.from(List.of("city")))
                        .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                        .build())
                .build();
        Response response = client.responses().create(ask("Weather?").addTool(weather).build());
        assertEquals("get_weather", item(response, 0).asFunctionCall().name().orElseThrow());
        assertEquals("{\"city\":\"Paris\"}", item(response, 0).asFunctionCall().arguments().orElseThrow());
    }

    @Test
    void json() {
        City city = client.responses().create(ask("Paris").text(City.class).build()).output().orElseThrow().stream()
                .flatMap(item -> item.message().stream())
                .flatMap(message -> message.content().orElseThrow().stream())
                .map(content -> content.asOutputText())
                .findFirst()
                .orElseThrow();
        assertEquals("Paris", city.city);
        assertEquals(2100000, city.population);
    }

    @Test
    void webSearch() {
        WebSearchTool search = WebSearchTool.builder().type(WebSearchTool.Type.WEB_SEARCH).build();
        Response response = client.responses().create(ask("News?").addTool(search).build());
        assertTrue(item(response, 0).isWebSearchCall());
        assertEquals(
                "https://nasa.gov/news",
                item(response, 1).asMessage().content().orElseThrow().get(0).asOutputText().annotations().orElseThrow().get(0).asUrlCitation().url().orElseThrow());
    }

    @Test
    void chatCompletions() {
        assertEquals(ANSWER, client.chat().completions().create(chat()).choices().orElseThrow().get(0).message().orElseThrow().content().orElseThrow());
        try (StreamResponse<ChatCompletionChunk> chunks = client.chat().completions().createStreaming(chat())) {
            String text = chunks.stream()
                    .flatMap(chunk -> chunk.choices().orElseThrow().get(0).delta().orElseThrow().content().stream())
                    .collect(Collectors.joining());
            assertEquals(ANSWER, text);
        }
    }

    @Test
    void models() {
        assertTrue(client.models().list().items().stream().anyMatch(model -> model.id().orElseThrow().equals(MODEL)));
    }

    @Test
    void retries() {
        assertEquals(ANSWER, TensorAI.outputText(client.responses().create(ask("busy").build())));
    }

    @Test
    void errors() {
        TensorAI wrong = new TensorAI(SETTINGS, options -> options.apiKey("wrong"));
        UnauthorizedException error = assertThrows(UnauthorizedException.class, () -> wrong.models().list());
        assertEquals("invalid_api_key", error.code().orElseThrow());
        // OPENAI_API_KEY is set, and still isn't used.
        Exception missing = assertThrows(IllegalStateException.class, () -> new TensorAI(Map.of(), options -> {}));
        assertTrue(missing.getMessage().contains("TENSORAI_API_KEY"));
    }
}
