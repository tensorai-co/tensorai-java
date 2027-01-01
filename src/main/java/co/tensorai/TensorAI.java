package co.tensorai;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.StringJoiner;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/** Calls the API. Use one client for all requests; it can run many at once. */
public final class TensorAI {
  /** This library's version. */
  public static final String VERSION = "0.2.0";

  private static final String BASE_URL = "http://localhost:8000/v1";

  private final HttpClient http;
  private final String baseUrl;
  private final Map<String, String> headers;
  private final Duration timeout;
  private final int maxRetries;
  /** How often {@link Models#watch} asks, in milliseconds. The tests change it. */
  long watchEvery = 1000;

  private TensorAI(Builder settings) {
    String key = settings.setting(settings.apiKey, "TENSORAI_API_KEY");
    String address = settings.setting(settings.baseUrl, "TENSORAI_BASE_URL").replaceAll("/+$", "");
    if (address.isEmpty()) address = BASE_URL;
    if (path(address).isEmpty()) address += "/v1";
    baseUrl = address;
    timeout = settings.timeout;
    maxRetries = settings.maxRetries;
    headers = new LinkedHashMap<>(Map.of("User-Agent", "tensorai-java/" + VERSION, "Content-Type", "application/json"));
    headers.putAll(settings.headers);
    if (!key.isEmpty()) headers.put("Authorization", "Bearer " + key);
    try {
      headers.forEach(HttpRequest.newBuilder()::header);
    } catch (IllegalArgumentException e) {
      throw new TensorAIException("The API key or a header has characters it can't have.", "invalid_header"); // Its own message would show the key.
    }
    http = HttpClient.newBuilder()
        // The API never redirects, so a redirect is a mistake in the address.
        .followRedirects(HttpClient.Redirect.NEVER)
        // Without HTTPS, Java would first ask to switch to HTTP/2, which some local engines don't expect.
        .version(address.startsWith("https") ? HttpClient.Version.HTTP_2 : HttpClient.Version.HTTP_1_1)
        .build();
  }

  /** Uses TENSORAI_API_KEY and TENSORAI_BASE_URL. */
  public static TensorAI create() {
    return builder().build();
  }

  /** Changes the settings. */
  public static Builder builder() {
    return new Builder();
  }

  /** Where requests go. */
  public String baseUrl() {
    return baseUrl;
  }

  /** Answers, with thinking, tools and web search. */
  public Responses responses() {
    return new Responses();
  }

  /** Chat Completions, the older format. */
  public Chat chat() {
    return new Chat();
  }

  /** Lists and manages the server's models. */
  public Models models() {
    return new Models();
  }

  /** oLLM's version, GPU and disk. This needs the scope server:read. */
  public Server server() {
    return get("GET", "/server", "server", null, Server::new);
  }

  /** Turns a picture, the bytes of a PNG, JPEG, WebP or GIF file, into an address that has all of it. Use it for pictures of your own. oLLM only takes these, and never fetches one from the internet. */
  public static String imageUrl(byte[] picture) {
    String start = new String(picture, 0, Math.min(4, picture.length), StandardCharsets.ISO_8859_1);
    String type = "application/octet-stream";
    if (start.equals("\u0089PNG")) type = "image/png";
    if (start.startsWith("\u00ff\u00d8\u00ff")) type = "image/jpeg";
    if (start.equals("GIF8")) type = "image/gif";
    if (start.equals("RIFF")) type = "image/webp";
    return "data:" + type + ";base64," + Base64.getEncoder().encodeToString(picture);
  }

  private static String path(String address) {
    try {
      URI uri = URI.create(address);
      if (("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) && uri.getHost() != null) return uri.getPath();
    } catch (IllegalArgumentException e) {
      // The same problem, and the same answer.
    }
    throw new TensorAIException("The base URL must look like http://localhost:8000/v1, not \"" + address + "\".", "invalid_base_url");
  }

  /** Sends a request, and again if that may help. */
  private <B> B send(String method, String path, JsonObject request, boolean stream, BodyHandler<B> handler, Function<B, String> read) {
    HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path));
    headers.forEach(builder::header);
    if (request != null) {
      Map<String, Object> body = new LinkedHashMap<>(request.json());
      if (stream) body.put("stream", true);
      builder.method(method, HttpRequest.BodyPublishers.ofString(Json.write(body)));
    } else if (!method.equals("GET")) {
      builder.method(method, HttpRequest.BodyPublishers.noBody());
    }
    for (int attempt = 0; ; attempt++) {
      double wait = Math.min(0.5 * Math.pow(2, attempt), 8) * ThreadLocalRandom.current().nextDouble(0.75, 1.25);
      TensorAIException error;
      CompletableFuture<HttpResponse<B>> sent = http.sendAsync(builder.build(), handler);
      try {
        HttpResponse<B> response = sent.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        if (response.statusCode() / 100 == 2) return response.body();
        error = TensorAIException.fromStatus(response.statusCode(), read.apply(response.body()));
        String after = response.headers().firstValue("Retry-After").orElse("");
        if (after.matches("\\d{1,9}(\\.\\d+)?")) wait = Double.parseDouble(after);
      } catch (TimeoutException e) {
        sent.cancel(true);
        throw new TensorAIException("The server took too long.", "timeout", 0, null, e);
      } catch (ExecutionException e) {
        error = TensorAIException.broken(e.getCause());
      } catch (UncheckedIOException e) {
        error = TensorAIException.broken(e.getCause());
      } catch (InterruptedException e) {
        sent.cancel(true);
        throw interrupted(e);
      }
      int status = error.status();
      boolean temporary = "connection_failed".equals(error.code()) || status == 408 || status == 429 || status >= 500;
      if (!temporary || attempt >= maxRetries || wait > 60) throw error;
      pause((long) (wait * 1000));
    }
  }

  private static void pause(long milliseconds) {
    try {
      Thread.sleep(milliseconds);
    } catch (InterruptedException e) {
      throw interrupted(e);
    }
  }

  private static TensorAIException interrupted(InterruptedException cause) {
    Thread.currentThread().interrupt();
    return new TensorAIException("The thread was interrupted.", "interrupted", 0, null, cause);
  }

  private <T> T get(String method, String path, String shape, JsonObject request, Function<Map<String, Object>, T> wrap) {
    return wrap.apply(decode(send(method, path, request, false, BodyHandlers.ofString(), text -> text), shape));
  }

  private <T> Stream<T> stream(String path, String shape, JsonObject request, Function<Map<String, Object>, T> wrap, Predicate<T> last) {
    InputStream body = send("POST", path, request, true, BodyHandlers.ofInputStream(), TensorAI::readAll);
    Events<T> events = new Events<>(body, shape, wrap, last);
    return StreamSupport.stream(events, false).onClose(events::close);
  }

  private static String readAll(InputStream body) {
    try (body) {
      return new String(body.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Map<String, Object> decode(String text, String shape) {
    Object json;
    try {
      json = Json.parse(text);
    } catch (IllegalArgumentException e) {
      throw TensorAIException.invalid("it isn't JSON");
    }
    String problem = Spec.check(json, shape, "");
    if (problem != null) throw TensorAIException.invalid(problem);
    return JsonObject.cast(json);
  }

  /** Turns the lines of a stream into events. */
  private static final class Events<T> extends Spliterators.AbstractSpliterator<T> {
    private final BufferedReader lines;
    private final String shape;
    private final Function<Map<String, Object>, T> wrap;
    private final Predicate<T> last;
    private boolean done;

    Events(InputStream body, String shape, Function<Map<String, Object>, T> wrap, Predicate<T> last) {
      super(Long.MAX_VALUE, Spliterator.ORDERED | Spliterator.NONNULL);
      this.lines = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8));
      this.shape = shape;
      this.wrap = wrap;
      this.last = last;
    }

    @Override
    public boolean tryAdvance(Consumer<? super T> action) {
      if (done) return false;
      T event;
      try {
        String data = next();
        if (data.equals("[DONE]")) {
          close();
          return false;
        }
        TensorAIException failure = failure(data);
        if (failure != null) throw failure;
        event = wrap.apply(decode(data, shape));
      } catch (IOException e) {
        close();
        throw TensorAIException.broken(e);
      } catch (TensorAIException e) {
        close();
        throw e;
      }
      action.accept(event);
      if (last.test(event)) close();
      return true;
    }

    /** The data of the next event. */
    private String next() throws IOException {
      StringJoiner data = new StringJoiner("\n").setEmptyValue("");
      for (String line; (line = lines.readLine()) != null; ) {
        if (line.startsWith("data:")) data.add(line.substring(line.startsWith("data: ") ? 6 : 5));
        if (line.isEmpty() && data.length() > 0) return data.toString();
      }
      throw new TensorAIException("The stream ended before the answer was complete.", "stream_ended");
    }

    /** The error in an event, or in {"error": …}, which a server may send in place of one. */
    private static TensorAIException failure(String data) {
      try {
        Object json = Json.parse(data);
        if (!(json instanceof Map)) return null;
        Object error = ((Map<?, ?>) json).get("error");
        if (error == null && "error".equals(((Map<?, ?>) json).get("type"))) error = json;
        return error == null ? null : TensorAIException.from(error, 0);
      } catch (IllegalArgumentException e) {
        return null; // decode explains it.
      }
    }

    void close() {
      done = true;
      try {
        lines.close();
      } catch (IOException e) {
        // There's nothing left to read.
      }
    }
  }

  /** The Responses API. */
  public final class Responses {
    private Responses() {}

    /** Returns the whole answer at once. */
    public Response create(ResponseRequest request) {
      Response response = get("POST", "/responses", "response", request, Response::new);
      TensorAIException failure = response.failure();
      if (failure != null) throw failure;
      return response;
    }

    /** Returns the answer's events as they come. Close the stream if you stop early. */
    public Stream<ResponseEvent> stream(ResponseRequest request) {
      return TensorAI.this.stream("/responses", "event", request, ResponseEvent::new, event -> {
        if ("response.failed".equals(event.type()) && event.response().failure() != null) throw event.response().failure();
        return List.of("response.completed", "response.incomplete", "response.failed").contains(event.type());
      });
    }
  }

  /** Chat Completions, the older format. */
  public final class Chat {
    private Chat() {}

    /** The Chat Completions API. */
    public Completions completions() {
      return new Completions();
    }
  }

  /** The Chat Completions API. */
  public final class Completions {
    private Completions() {}

    /** Returns the whole answer at once. */
    public ChatCompletion create(ChatRequest request) {
      return get("POST", "/chat/completions", "completion", request, ChatCompletion::new);
    }

    /** Returns the answer's parts as they come. Close the stream if you stop early. */
    public Stream<ChatCompletion> stream(ChatRequest request) {
      return TensorAI.this.stream("/chat/completions", "chunk", request, ChatCompletion::new, part -> false);
    }
  }

  /**
   * Lists and manages the server's models.
   *
   * <p>list and get work with any server. The rest is oLLM's own, and needs a key with the scope
   * models:write, or a server on your own computer that has no keys.
   */
  public final class Models {
    private Models() {}

    /** The models that requests can use. */
    public List<Model> list() {
      return list(false, null);
    }

    /**
     * The models that fit.
     *
     * @param includeAvailable also those that aren't downloaded, which needs the scope models:read
     * @param capability only models that can do this, such as "tools" or "image", or null for all
     */
    public List<Model> list(boolean includeAvailable, String capability) {
      StringJoiner query = new StringJoiner("&", "?", "").setEmptyValue("");
      if (includeAvailable) query.add("include_available=true");
      if (capability != null) query.add("capability=" + encode(capability));
      return TensorAI.this.get("GET", "/models" + query, "models", null, ModelList::new).data();
    }

    /** One model. */
    public Model get(String id) {
      return one("GET", id, "");
    }

    /** Starts a download and returns at once. It goes on without you. {@link #watch} shows its progress. */
    public Model download(String id) {
      return TensorAI.this.get("POST", "/models", "model", new JsonObject(Map.of("model", id)) {}, Model::new);
    }

    /** Follows a download or a load until it's done. Gives the model at the start and after each change, and throws an error if it failed or somebody stopped it. */
    public Stream<Model> watch(String id) {
      return StreamSupport.stream(new Progress(id), false);
    }

    /** Starts to put a model on the GPU, in place of the one that's there, and returns at once. */
    public Model load(String id) {
      return one("POST", id, "/load");
    }

    /** Frees the GPU, and returns when that's done. Running answers are finished first. */
    public Model unload(String id) {
      return one("POST", id, "/unload");
    }

    /** Deletes a model, or stops its download. A loaded model has to be unloaded first. */
    public void delete(String id) {
      TensorAI.this.get("DELETE", "/models/" + encode(id), "deleted", null, Model::new);
    }

    private Model one(String method, String id, String action) {
      return TensorAI.this.get(method, "/models/" + encode(id) + action, "model", null, Model::new);
    }

    private String encode(String text) {
      return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }
  }

  /** Asks about a model until it's done. */
  private final class Progress extends Spliterators.AbstractSpliterator<Model> {
    private final String id;
    private Model last;
    private boolean done;
    private TensorAIException failure;

    Progress(String id) {
      super(Long.MAX_VALUE, Spliterator.ORDERED | Spliterator.NONNULL);
      this.id = id;
    }

    @Override
    public boolean tryAdvance(Consumer<? super Model> action) {
      while (!done) {
        if (last != null) pause(watchEvery);
        Model before = last;
        last = models().get(id);
        done = !List.of("queued", "downloading", "loading").contains(String.valueOf(last.status()));
        boolean stopped = done && before != null && "available".equals(last.status());
        if (stopped) failure = new TensorAIException("The download of " + id + " was stopped.", "download_stopped");
        else if (done && last.error() != null) failure = new TensorAIException(last.error(), "failed".equals(last.status()) ? "download_failed" : "load_failed");
        if (before == null || !Objects.equals(before.status(), last.status()) || before.downloadedBytes() != last.downloadedBytes()) {
          action.accept(last);
          return true;
        }
      }
      if (failure != null) throw failure;
      return false;
    }
  }

  private static final class ModelList extends JsonObject {
    ModelList(Map<String, Object> json) {
      super(json);
    }

    List<Model> data() {
      return list("data", Model::new);
    }
  }

  /** The settings of a client. */
  public static final class Builder {
    private final Map<String, String> headers = new LinkedHashMap<>();
    private String apiKey;
    private String baseUrl;
    private Duration timeout = Duration.ofMinutes(10);
    private int maxRetries = 2;
    /** Where settings come from. The tests replace it. */
    Function<String, String> environment = System::getenv;

    private Builder() {}

    /** The key, which {@code ollm key add} makes. The default is TENSORAI_API_KEY. */
    public Builder apiKey(String key) {
      apiKey = key;
      return this;
    }

    /** The address of your server, such as https://gpu.example.com/v1. Without a path, /v1 is added. The default is TENSORAI_BASE_URL, or else oLLM on this computer. */
    public Builder baseUrl(String address) {
      baseUrl = address;
      return this;
    }

    /** The longest wait for an answer to start. The default is 10 minutes. */
    public Builder timeout(Duration longest) {
      timeout = longest;
      return this;
    }

    /** How often a failed request is sent again. The default is 2. */
    public Builder maxRetries(int times) {
      maxRetries = times;
      return this;
    }

    /** Adds a header to every request. */
    public Builder header(String name, String value) {
      headers.put(name, value);
      return this;
    }

    /** Makes the client. */
    public TensorAI build() {
      return new TensorAI(this);
    }

    private String setting(String own, String name) {
      String value = own == null || own.isBlank() ? environment.apply(name) : own;
      return value == null ? "" : value.trim();
    }
  }
}
