package co.tensorai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * These talk to a real server, such as vLLM. The README shows how to start one:
 *
 * <pre>TENSORAI_BASE_URL=http://localhost:8000/v1 mvn test -Dtest=EndToEndTest</pre>
 */
@EnabledIfEnvironmentVariable(named = "TENSORAI_BASE_URL", matches = ".+")
class EndToEndTest {
  static final Map<String, ?> CITY = Map.of("type", "object", "properties", Map.of("city", Map.of("type", "string")), "required", List.of("city"), "additionalProperties", false);
  static TensorAI client;
  static String model;

  @BeforeAll
  static void start() {
    client = TensorAI.create();
    model = client.models().list().get(0).id();
  }

  @Test
  void answers() {
    Response response = client.responses().create(new ResponseRequest(model, "Say hello."));
    assertFalse(response.outputText().isEmpty());
    assertTrue(response.usage().outputTokens() > 0);
  }

  @Test
  void streams() {
    List<ResponseEvent> events = client.responses().stream(new ResponseRequest(model, "Count to five.")).collect(Collectors.toList());
    String text = events.stream().map(ResponseEvent::outputText).collect(Collectors.joining());
    assertFalse(text.isEmpty());
    assertEquals(events.get(events.size() - 1).response().outputText(), text);
  }

  @Test
  void thinks() {
    // Qwen3.5's small models only think when asked to, with an option that isn't in the OpenAI spec.
    Response response = client.responses().create(new ResponseRequest(model, "What is 17 + 25?").set("chat_template_kwargs", Map.of("enable_thinking", true)));
    assertEquals("reasoning", response.output().get(0).type());
    assertFalse(response.output().get(0).content().get(0).text().isEmpty());
    assertFalse(response.outputText().isEmpty());
  }

  @Test
  void callsFunctions() {
    Tool weather = Tool.function("get_weather", "Gets the weather in a city.", CITY);
    List<Item> input = new ArrayList<>(List.of(Item.user("What's the weather in Paris? Use the tool.")));
    Response response = client.responses().create(new ResponseRequest(model, input).tools(weather));
    Item call = response.functionCalls().get(0);
    assertEquals("get_weather", call.name());
    assertTrue(((Map<?, ?>) Json.parse(call.arguments())).containsKey("city"));
    input.addAll(response.output());
    input.add(Item.functionOutput(call.callId(), "Sunny, 21 degrees"));
    assertFalse(client.responses().create(new ResponseRequest(model, input).tools(weather)).outputText().isEmpty());
  }

  @Test
  void writesJson() {
    Response response = client.responses().create(new ResponseRequest(model, "What is the capital of France?").jsonSchema("city", CITY));
    assertTrue(((Map<?, ?>) Json.parse(response.outputText())).get("city") instanceof String, response.outputText());
  }

  @Test
  void chats() {
    ChatRequest request = new ChatRequest(model, "Say hello.");
    assertFalse(client.chat().completions().create(request).text().isEmpty());
    assertFalse(client.chat().completions().stream(request).map(ChatCompletion::text).collect(Collectors.joining()).isEmpty());
  }

  @Test
  void explainsUnknownModels() {
    assertEquals(404, assertThrows(TensorAIException.class, () -> client.models().get("no-such-model")).status());
  }
}
