package co.tensorai;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class TensorAITest {
  static final String TEXT = "{\"type\":\"output_text\",\"text\":\"Hello 🌊\",\"annotations\":[],\"logprobs\":[]}";
  static final String MESSAGE = "{\"id\":\"msg_1\",\"type\":\"message\",\"status\":\"completed\",\"role\":\"assistant\",\"content\":[" + TEXT + "]}";
  static final String FAILED = "{\"id\":\"r\",\"object\":\"response\",\"created_at\":1,\"status\":\"failed\",\"model\":\"m\",\"output\":[],\"error\":{\"code\":\"server_error\",\"message\":\"Broke.\"}}";
  static final ResponseRequest QUESTION = new ResponseRequest("m", "Hello");

  record Reply(int status, String body) {}

  record Sent(String line, Map<String, List<String>> headers, Map<?, ?> body) {}

  HttpServer server;
  List<Sent> sent = new ArrayList<>();
  List<Reply> replies;

  /** Answers each request with the next reply (the last one repeats) and records what was sent. */
  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      Reply reply = replies.get(Math.min(sent.size(), replies.size() - 1));
      sent.add(new Sent(exchange.getRequestMethod() + " " + exchange.getRequestURI(), exchange.getRequestHeaders(), body.isEmpty() ? null : (Map<?, ?>) Json.parse(body)));
      exchange.getResponseHeaders().set("Retry-After", "0");
      exchange.sendResponseHeaders(reply.status(), 0);
      try (var out = exchange.getResponseBody()) {
        for (byte part : reply.body().getBytes(StandardCharsets.UTF_8)) { // One byte at a time, as a slow network might.
          out.write(part);
          out.flush();
        }
      } catch (IOException e) {
        // The client had enough.
      }
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  String address() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  TensorAI client() {
    return TensorAI.builder().apiKey("test-key").baseUrl(address()).build();
  }

  void reply(String... bodies) {
    reply(Stream.of(bodies).map(body -> new Reply(200, body)).toArray(Reply[]::new));
  }

  void reply(Reply... all) {
    sent.clear();
    replies = List.of(all);
  }

  static String response(String... output) {
    return "{\"id\":\"resp_1\",\"object\":\"response\",\"created_at\":1,\"status\":\"completed\",\"model\":\"m\",\"error\":null,\"incomplete_details\":null,\"output\":[" + String.join(",", output)
        + "],\"usage\":{\"input_tokens\":5,\"input_tokens_details\":{\"cached_tokens\":0},\"output_tokens\":7,\"output_tokens_details\":{\"reasoning_tokens\":3},\"total_tokens\":12}}";
  }

  static String event(String type, String fields) {
    return "data: {\"type\":\"" + type + "\",\"sequence_number\":1" + fields + "}\n\n";
  }

  static String delta(String text) {
    return event("response.output_text.delta", ",\"item_id\":\"msg_1\",\"output_index\":0,\"content_index\":0,\"delta\":\"" + text + "\"");
  }

  static TensorAIException fails(String code, String words, Executable run) {
    TensorAIException error = assertThrows(TensorAIException.class, run);
    assertEquals(code, error.code());
    assertTrue(error.getMessage().contains(words), error.getMessage());
    return error;
  }

  @Test
  void answers() {
    reply(response("{\"id\":\"rs_1\",\"type\":\"reasoning\",\"summary\":[],\"content\":[{\"type\":\"reasoning_text\",\"text\":\"Hmm\"}]}", MESSAGE));
    Response answer = client().responses().create(new ResponseRequest("m", "Hello \"🌊\"\n").effort("high").set("top_k", 5));
    assertEquals("Hello 🌊", answer.outputText());
    assertEquals("Hmm", answer.output().get(0).content().get(0).text());
    assertEquals(3, answer.usage().reasoningTokens());

    assertEquals("POST /v1/responses", sent.get(0).line());
    Map<String, List<String>> headers = sent.get(0).headers();
    assertEquals(List.of("Bearer test-key"), headers.get("Authorization"));
    assertEquals(List.of("tensorai-java/" + TensorAI.VERSION), headers.get("User-agent"));
    assertEquals(Map.of("model", "m", "input", "Hello \"🌊\"\n", "reasoning", Map.of("effort", "high"), "top_k", 5L), sent.get(0).body());
    assertFalse(headers.toString().toLowerCase().contains("openai") || headers.toString().contains("theirs"), headers.toString());
  }

  @Test
  void streams() {
    String odd = event("response.new_kind", ",\"delta\":{\"a\":1}");
    reply(": keep-alive\n\nevent: x\r\n" + delta("Hello ") + delta("🌊") + odd + event("response.completed", ",\"response\":" + response(MESSAGE)));
    List<ResponseEvent> events = client().responses().stream(QUESTION).collect(Collectors.toList());
    assertEquals("Hello 🌊", events.stream().map(ResponseEvent::outputText).collect(Collectors.joining()));
    assertEquals("Hello 🌊", events.get(events.size() - 1).response().outputText());
    assertEquals(true, sent.get(0).body().get("stream"));
    assertFalse(QUESTION.json().containsKey("stream"));
    try (Stream<ResponseEvent> early = client().responses().stream(QUESTION)) {
      assertEquals("Hello ", early.findFirst().orElseThrow().delta());
    }
  }

  /** Some servers leave these details out. */
  @Test
  void readsLocalEngines() {
    String end = response(MESSAGE.replace("\"logprobs\":[]", "\"logprobs\":null")).replace("\"output_tokens_details\":{\"reasoning_tokens\":3},", "");
    reply("data: {\"type\":\"response.created\",\"response\":{\"id\":\"r\",\"object\":\"response\",\"status\":\"in_progress\"}}\n\ndata: {\"type\":\"response.completed\",\"response\":" + end + "}\n\n");
    List<Response> all = client().responses().stream(QUESTION).map(ResponseEvent::response).collect(Collectors.toList());
    assertEquals(List.of("", "Hello 🌊"), all.stream().map(Response::outputText).collect(Collectors.toList()));
    assertEquals(0, all.get(1).usage().reasoningTokens());
  }

  @Test
  void callsFunctions() {
    String call = "{\"id\":\"fc_1\",\"type\":\"function_call\",\"status\":\"completed\",\"call_id\":\"call_1\",\"name\":\"get_weather\",\"arguments\":\"{\\\"city\\\":\\\"Paris\\\"}\",\"their_own\":1}";
    reply(response(call), response(MESSAGE));
    List<Item> input = new ArrayList<>(List.of(Item.user("Weather?")));
    Response answer = client().responses().create(new ResponseRequest("m", input).tools(Tool.function("get_weather", "", Map.of())));
    Item asked = answer.functionCalls().get(0);
    assertEquals(Map.of("city", "Paris"), Json.parse(asked.arguments()));
    input.addAll(answer.output());
    input.add(Item.functionOutput(asked.callId(), "Sunny"));
    client().responses().create(new ResponseRequest("m", input));
    Object want = Json.parse("[{\"type\":\"message\",\"role\":\"user\",\"content\":[{\"type\":\"input_text\",\"text\":\"Weather?\"}]}," + call + ",{\"type\":\"function_call_output\",\"call_id\":\"call_1\",\"output\":\"Sunny\"}]");
    assertEquals(want, sent.get(1).body().get("input"));
  }

  @Test
  void searchesTheWeb() {
    String cited = MESSAGE.replace("\"annotations\":[]", "\"annotations\":[{\"type\":\"url_citation\",\"start_index\":0,\"end_index\":4,\"url\":\"https://nasa.gov\",\"title\":\"NASA\"}]");
    reply(response("{\"id\":\"ws_1\",\"type\":\"web_search_call\",\"status\":\"completed\",\"action\":{\"type\":\"search\"}}", "{\"type\":\"a_new_kind\",\"status\":7}", cited));
    List<Item> output = client().responses().create(new ResponseRequest("m", "News?").tools(Tool.webSearch())).output();
    assertEquals("a_new_kind", output.get(1).type());
    assertEquals("https://nasa.gov", output.get(2).content().get(0).annotations().get(0).url());
    assertEquals(List.of(Map.of("type", "web_search")), sent.get(0).body().get("tools"));
  }

  @Test
  void chats() {
    String head = "{\"id\":\"chat_1\",\"object\":\"x\",\"created\":1,\"model\":\"m\",\"choices\":[{\"index\":0,";
    String call = "{\"id\":\"call_1\",\"type\":\"function\",\"function\":{\"name\":\"f\",\"arguments\":\"{}\"}}";
    String chunk = "data: " + head + "\"delta\":{\"content\":\"%s\"},\"finish_reason\":null}]}\n\n";
    reply(head + "\"message\":{\"role\":\"assistant\",\"content\":null,\"reasoning_content\":\"Hmm\",\"tool_calls\":[" + call + "]},\"finish_reason\":\"tool_calls\"}]}", String.format(chunk, "Hello") + String.format(chunk, " 🌊") + "data: [DONE]\n\n");
    ChatCompletion answer = client().chat().completions().create(new ChatRequest("m", "Hello"));
    assertEquals("f", answer.choices().get(0).message().toolCalls().get(0).name());
    assertEquals("", answer.text());
    assertEquals("Hmm", answer.choices().get(0).message().reasoningContent());
    assertEquals("POST /v1/chat/completions", sent.get(0).line());
    ChatRequest next = new ChatRequest("m", List.of(Message.user("Hello"), answer.choices().get(0).message(), Message.tool("call_1", "1")));
    assertEquals("Hello 🌊", client().chat().completions().stream(next).map(ChatCompletion::text).collect(Collectors.joining()));
    assertEquals(Json.parse("{\"role\":\"assistant\",\"content\":null,\"reasoning_content\":\"Hmm\",\"tool_calls\":[" + call + "]}"), ((List<?>) sent.get(1).body().get("messages")).get(1));
  }

  @Test
  void showsPictures() {
    String picture = TensorAI.imageUrl(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});
    assertEquals("data:image/png;base64,iVBORw0KGgo=", picture);
    assertTrue(TensorAI.imageUrl(new byte[] {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0}).startsWith("data:image/jpeg;"));
    reply(response(MESSAGE), "{\"id\":\"c\",\"object\":\"x\",\"created\":1,\"model\":\"m\",\"choices\":[]}");
    client().responses().create(new ResponseRequest("m", List.of(Item.user("What?", picture))));
    client().chat().completions().create(new ChatRequest("m", List.of(Message.user("What?", picture))));
    Object parts = List.of(Map.of("type", "input_text", "text", "What?"), Map.of("type", "input_image", "image_url", picture));
    assertEquals(List.of(Map.of("type", "message", "role", "user", "content", parts)), sent.get(0).body().get("input"));
    parts = List.of(Map.of("type", "text", "text", "What?"), Map.of("type", "image_url", "image_url", Map.of("url", picture)));
    assertEquals(List.of(Map.of("role", "user", "content", parts)), sent.get(1).body().get("messages"));
  }

  /** A model as oLLM describes it. */
  static String model(String status, int progress, String error) {
    return "{\"id\":\"qwen3.5:4b@fp8\",\"object\":\"model\",\"created\":1,\"owned_by\":\"Alibaba\",\"status\":\"" + status + "\",\"progress\":" + progress
        + ",\"error\":" + (error == null ? "null" : "\"" + error + "\"") + ",\"bytes\":200,\"downloaded_bytes\":" + progress * 2
        + ",\"memory_bytes\":300,\"versions\":[\"bf16\",\"fp8\"],\"architecture\":{\"input_modalities\":[\"text\",\"image\"],\"output_modalities\":[\"text\"]},\"capabilities\":[\"tools\"]}";
  }

  @Test
  void managesModels() {
    String id = "qwen3.5:4b@fp8";
    String about = "{\"object\":\"server\",\"version\":\"0.9.0\",\"started_at\":1,\"model\":null,\"disk\":{\"free_bytes\":9,\"models_bytes\":8},"
        + "\"devices\":[{\"id\":\"cuda:0\",\"name\":\"A40\",\"memory_bytes\":48,\"free_memory_bytes\":47}]}";
    reply("{\"object\":\"list\",\"data\":[" + model("available", 0, null) + "]}", model("downloading", 0, null), model("loading", 100, null), model("downloaded", 100, null),
        "{\"id\":\"" + id + "\",\"object\":\"model\",\"deleted\":true}", about);
    TensorAI client = client();
    Model first = client.models().list(true, "tools").get(0);
    assertEquals(List.of("text", "image"), first.architecture().inputModalities());
    assertEquals(List.of("tools"), first.capabilities());
    assertEquals("downloading", client.models().download(id).status());
    assertEquals("loading", client.models().load(id).status());
    assertEquals(200, client.models().unload(id).bytes());
    client.models().delete(id);
    Server server = client.server();
    assertEquals("0.9.0", server.version());
    assertNull(server.model());
    assertEquals(47, server.devices().get(0).freeMemoryBytes());
    assertEquals(8, server.disk().modelsBytes());
    assertEquals(Map.of("model", id), sent.get(1).body());
    String path = " /v1/models/qwen3.5%3A4b%40fp8";
    List<String> want = List.of("GET /v1/models?include_available=true&capability=tools", "POST /v1/models", "POST" + path + "/load", "POST" + path + "/unload", "DELETE" + path, "GET /v1/server");
    assertEquals(want, sent.stream().map(Sent::line).collect(Collectors.toList()));
  }

  @Test
  void watchesModels() {
    watches(model("downloaded", 100, null), "downloaded 100", null);
    watches(model("failed", 50, "no space"), "failed 50", "download_failed");
    watches(model("downloaded", 100, "too large"), "downloaded 100", "load_failed");
    watches(model("available", 0, null), "available 0", "download_stopped");
    // Other servers say nothing about the status, so there is nothing to wait for.
    reply("{\"id\":\"m\",\"object\":\"model\",\"created\":1,\"owned_by\":\"us\"}");
    assertEquals(1, client().models().watch("m").collect(Collectors.toList()).size());
  }

  private void watches(String last, String end, String code) {
    reply(model("queued", 0, null), model("downloading", 50, null), model("downloading", 50, null), last);
    TensorAI client = client();
    client.watchEvery = 1;
    List<String> seen = new ArrayList<>();
    Executable run = () -> client.models().watch("qwen3.5:4b@fp8").forEach(model -> seen.add(model.status() + " " + model.progress()));
    if (code == null) assertDoesNotThrow(run);
    else fails(code, "", run);
    assertEquals(List.of("queued 0", "downloading 50", end), seen);
  }

  @Test
  void listsModels() {
    String model = "{\"id\":\"a/b\",\"object\":\"model\",\"created\":1,\"owned_by\":\"us\"}";
    reply("{\"object\":\"list\",\"data\":[" + model + "]}", model);
    assertEquals("a/b", client().models().list().get(0).id());
    assertEquals("us", client().models().get("a/b").ownedBy());
    assertEquals("GET /v1/models/a%2Fb", sent.get(1).line());
  }

  @Test
  void retries() {
    Reply busy = new Reply(429, "{\"error\":{\"message\":\"Slow down.\",\"type\":\"x\",\"code\":\"rate_limit_exceeded\",\"param\":null}}");
    reply(busy, new Reply(503, "oops"), new Reply(200, response(MESSAGE)));
    assertEquals("Hello 🌊", client().responses().create(QUESTION).outputText());
    assertEquals(3, sent.size());
    reply(busy);
    assertEquals(429, fails("rate_limit_exceeded", "Slow down. (status 429)", () -> client().responses().create(QUESTION)).status());
    assertEquals(3, sent.size());
  }

  @Test
  void explainsErrors() throws IOException {
    reply(new Reply(400, "{\"error\":{\"message\":\"Bad.\",\"type\":\"x\",\"code\":\"invalid_value\",\"param\":\"input\"}}"));
    assertEquals("input", fails("invalid_value", "Bad.", () -> client().responses().stream(QUESTION)).param());
    assertEquals(1, sent.size());
    reply(new Reply(404, "page not found"));
    assertNull(fails(null, "page not found (status 404)", () -> client().models().list()).code());
    fails("connection_failed", "", () -> TensorAI.builder().baseUrl("http://127.0.0.1:1").maxRetries(0).build().models().list());
    fails("invalid_header", "characters", () -> TensorAI.builder().apiKey("a\nb").build());
    try (ServerSocket silent = new ServerSocket(0)) {
      TensorAI client = TensorAI.builder().baseUrl("http://127.0.0.1:" + silent.getLocalPort()).timeout(Duration.ofMillis(100)).build();
      fails("timeout", "too long", () -> client.models().list());
    }
  }

  /** Whatever breaks the spec is an error, and never an empty answer. */
  @Test
  void refusesBrokenAnswers() {
    String good = response(MESSAGE);
    Map.of(
        "<html>", "it isn't JSON",
        "[]", "the answer should be an object",
        good.replace("\"text\":\"Hello 🌊\"", "\"a\":1"), "output[0].content[0].text is missing",
        good.replace("\"Hello 🌊\"", "7"), "output[0].content[0].text should be text",
        good.replace("\"total_tokens\":12", "\"total_tokens\":\"12\""), "usage.total_tokens should be a number",
        good.replace("\"output\":", "\"out\":"), "output is missing").forEach((body, problem) -> {
          reply(body);
          fails("invalid_response", "specification: " + problem + ".", () -> client().responses().create(QUESTION));
        });
    reply(FAILED);
    fails("server_error", "Broke.", () -> client().responses().create(QUESTION));
  }

  @Test
  void refusesBrokenStreams() {
    Map.of(
        "", "stream_ended",
        event("response.failed", ",\"response\":" + FAILED), "server_error",
        event("error", ",\"code\":\"x\",\"message\":\"Broke.\",\"param\":null"), "x",
        "data: {\"error\":{\"message\":\"Broke.\",\"code\":\"y\"}}\n\n", "y",
        event("response.output_text.delta", ""), "invalid_response").forEach((end, code) -> {
          reply(delta("Hel") + end);
          StringBuilder text = new StringBuilder();
          fails(code, "", () -> client().responses().stream(QUESTION).forEach(event -> text.append(event.outputText())));
          assertEquals("Hel", text.toString());
        });
  }

  @Test
  void usesAnyAddress() {
    Map.of("", "/v1/models", "/", "/v1/models", "/v1/", "/v1/models", "/my/api", "/my/api/models").forEach((path, want) -> {
      reply("{\"object\":\"list\",\"data\":[]}");
      TensorAI.Builder builder = TensorAI.builder();
      builder.environment = Map.of("TENSORAI_BASE_URL", address() + path)::get;
      builder.build().models().list();
      assertEquals("GET " + want, sent.get(0).line());
      assertFalse(sent.get(0).headers().containsKey("Authorization")); // A local engine needs no key.
    });
    fails("invalid_base_url", "http://localhost:8000/v1", () -> TensorAI.builder().baseUrl("localhost:8000").build());
    TensorAI.Builder nothing = TensorAI.builder();
    nothing.environment = name -> null;
    assertEquals("http://localhost:8000/v1", nothing.build().baseUrl());
  }

  @Test
  void readsAndWritesJson() {
    String json = "{\"a\":[1,-2.5,1.0E30,true,null,\"\\u000a\\\"\\\\é\"],\"b\":{},\"c\":[]}";
    assertEquals(json, Json.write(Json.parse(json)));
    assertEquals("\b\f\n\r\t/🌊", Json.parse(" \"\\b\\f\\n\\r\\t\\/\\ud83c\\udf0a\" "));
    for (String bad : List.of("", "{", "[1,]", "{\"a\"}", "01", "+1", "\"a", "\"\\x\"", "\"\\u12\"", "nul", "1 2", "[".repeat(100_000))) {
      assertThrows(IllegalArgumentException.class, () -> Json.parse(bad), bad.length() > 9 ? "deep" : bad);
    }
    assertThrows(IllegalArgumentException.class, () -> Json.write(Double.NaN));
  }
}
