package co.tensorai;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseOutputItem;
import com.openai.models.responses.ResponseOutputMessage;
import com.openai.services.blocking.ChatService;
import com.openai.services.blocking.ModelService;
import com.openai.services.blocking.ResponseService;
import java.util.Collections;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Calls the TensorAI API. It has only the parts of the OpenAI format that TensorAI supports, and requests and answers
 * use the types from openai-java.
 *
 * <p>The key comes from TENSORAI_API_KEY, and TENSORAI_BASE_URL changes the address. OPENAI_ settings are never read,
 * so none of them are sent to TensorAI.
 */
public final class TensorAI implements AutoCloseable {
    public static final String VERSION = "0.1.0";
    public static final String BASE_URL = "https://api.tensorai.co/v1";

    private final OpenAIClient client;

    /** Uses the key in TENSORAI_API_KEY. */
    public TensorAI() {
        this(options -> {});
    }

    public TensorAI(String apiKey) {
        this(options -> options.apiKey(apiKey));
    }

    /** Sets more than the key, for example {@code new TensorAI(options -> options.maxRetries(5))}. */
    public TensorAI(Consumer<OpenAIOkHttpClient.Builder> options) {
        this(System.getenv(), options);
    }

    TensorAI(Map<String, String> environment, Consumer<OpenAIOkHttpClient.Builder> options) {
        OpenAIOkHttpClient.Builder builder = OpenAIOkHttpClient.builder()
                .baseUrl(environment.getOrDefault("TENSORAI_BASE_URL", BASE_URL))
                .replaceHeaders("User-Agent", "tensorai-java/" + VERSION);
        String key = environment.get("TENSORAI_API_KEY");
        if (key != null && !key.isEmpty()) {
            builder.apiKey(key);
        }
        options.accept(builder);
        try {
            client = builder.build();
        } catch (IllegalStateException e) {
            throw new IllegalStateException("No API key. Set TENSORAI_API_KEY, or pass a key to new TensorAI().", e);
        }
    }

    public ResponseService responses() {
        return client.responses();
    }

    public ChatService chat() {
        return client.chat();
    }

    public ModelService models() {
        return client.models();
    }

    /** The answer as plain text, without thinking, searches or function calls. */
    public static String outputText(Response response) {
        StringBuilder text = new StringBuilder();
        for (ResponseOutputItem item : response.output().orElse(Collections.emptyList())) {
            item.message().flatMap(ResponseOutputMessage::content).orElse(Collections.emptyList())
                    .forEach(part -> part.outputText().flatMap(output -> output.text()).ifPresent(text::append));
        }
        return text.toString();
    }

    /** Closes idle connections. Only needed if you create many clients. */
    @Override
    public void close() {
        client.close();
    }
}
