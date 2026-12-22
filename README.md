# TensorAI Java

The Java and Kotlin library for the [TensorAI](https://tensorai.co) API: open models, paid by the token.

> **Coming soon.** The TensorAI API isn't open yet and this library isn't released, so the steps below don't work yet.

```bash
implementation("co.tensorai:tensorai-java:0.1.0")  # Gradle
```

Set your key, which the library finds by itself:

```bash
export TENSORAI_API_KEY="your-key"
```

## Ask a question

```java
import co.tensorai.TensorAI;
import com.openai.models.responses.Response;
import com.openai.models.responses.ResponseCreateParams;

TensorAI client = new TensorAI();

Response response = client.responses()
        .create(ResponseCreateParams.builder().model("qwen3.5-9b").input("Write a haiku about the sea.").build());
System.out.println(TensorAI.outputText(response));
```

Requests and answers use the types from openai-java, as above. It runs on Java 8 or newer.

## Stream the answer

```java
try (StreamResponse<ResponseStreamEvent> events = client.responses().createStreaming(params)) {
    events.stream().forEach(event -> event.outputTextDelta().flatMap(part -> part.delta()).ifPresent(System.out::print));
}
```

Change the defaults like this: `new TensorAI(options -> options.maxRetries(5))`.

## What works

- **Responses**, with streaming, thinking, function calling, JSON and web search
- **Chat completions**, with streaming, thinking, function calling and JSON
- **The model list**

The client only has these, so you can't call something the API doesn't support.

The [docs](https://tensorai.co/docs) cover each of these.

## Settings

| Variable | What it does |
|---|---|
| `TENSORAI_API_KEY` | Your key |
| `TENSORAI_BASE_URL` | Another address, for testing |

If you use OpenAI too, your key and settings in `OPENAI_` variables aren't used, and are never sent to TensorAI.

## About the OpenAI format

This is TensorAI's own library. It isn't a fork of OpenAI's, and OpenAI doesn't make or endorse it. The TensorAI API uses the OpenAI format, which many companies share, and this library sends its requests with the open-source [openai-java](https://github.com/openai/openai-java) library.

## Test

The tests talk to [tensorai-test-server](https://github.com/tensorai-co/tensorai-test-server), so they don't use a real key. Start it with `go run .` in its folder, then:

```bash
mvn verify
```

## License

Apache 2.0
