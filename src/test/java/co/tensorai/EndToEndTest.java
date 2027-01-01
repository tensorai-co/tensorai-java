package co.tensorai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * These talk to a real server, such as oLLM. The README shows how to start one:
 *
 * <pre>TENSORAI_BASE_URL=http://localhost:8000/v1 mvn test -Dtest=EndToEndTest</pre>
 */
@EnabledIfEnvironmentVariable(named = "TENSORAI_BASE_URL", matches = ".+")
class EndToEndTest {
  static final Map<String, ?> CITY = Map.of("type", "object", "properties", Map.of("city", Map.of("type", "string")), "required", List.of("city"), "additionalProperties", false);
  /** A red square, as a PNG file. */
  static final byte[] RED = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAIAAAAlC+aJAAAAT0lEQVR42u3PQQkAAAgEsItw/dMZxQi+hcEKLNO+FgEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQGBywLQTQDx3uY1cQAAAABJRU5ErkJggg==");
  static TensorAI client;
  static Model about;
  static String model;

  @BeforeAll
  static void start() {
    client = TensorAI.create();
    about = client.models().list().get(0);
    model = about.id();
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
    assumeTrue(about.status() == null || about.capabilities().contains("reasoning"), "this model can't think");
    Response response = client.responses().create(new ResponseRequest(model, "How many times does the letter r appear in strawberry raspberry?").effort("high"));
    assertEquals("reasoning", response.output().get(0).type());
    assertFalse(response.output().get(0).content().get(0).text().isEmpty());
    assertFalse(response.outputText().isEmpty());
  }

  @Test
  void thinksInChats() {
    assumeTrue(about.capabilities().contains("reasoning"), "only for models on oLLM that can think");
    ChatRequest request = new ChatRequest(model, "How many times does the letter r appear in strawberry raspberry?").effort("high");
    assertFalse(client.chat().completions().create(request).choices().get(0).message().reasoningContent().isEmpty());
    assertTrue(client.chat().completions().stream(request).flatMap(part -> part.choices().stream()).anyMatch(choice -> choice.message().reasoningContent() != null));
  }

  @Test
  void sees() {
    assumeTrue(about.architecture().inputModalities().contains("image"), "only for models on oLLM that can see");
    String question = "Which color is this? One word.";
    String answer = client.responses().create(new ResponseRequest(model, List.of(Item.user(question, TensorAI.imageUrl(RED))))).outputText();
    assertTrue(answer.toLowerCase().contains("red"), answer);
    answer = client.chat().completions().create(new ChatRequest(model, List.of(Message.user(question, TensorAI.imageUrl(RED))))).text();
    assertTrue(answer.toLowerCase().contains("red"), answer);
  }

  @Test
  void managesModels() {
    assumeTrue(about.status() != null, "only oLLM can do this");
    Server server = client.server();
    assertFalse(server.version().isEmpty());
    assertTrue(server.disk().modelsBytes() > 0);
    assertTrue(client.models().list(true, null).size() > client.models().list().size());
    client.models().load(model);
    List<Model> seen = client.models().watch(model).collect(Collectors.toList());
    assertEquals("loaded", seen.get(seen.size() - 1).status());
    assertEquals("model_in_use", assertThrows(TensorAIException.class, () -> client.models().delete(model)).code());
    assertEquals("downloaded", client.models().unload(model).status());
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
