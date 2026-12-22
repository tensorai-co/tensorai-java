# TensorAI Java

The Java library for the [TensorAI](https://tensorai.co) API. It also works with your own server, or an engine on your computer.

It isn't on Maven Central yet, so get it from GitHub through [JitPack](https://jitpack.io). With Maven:

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>

<dependency>
  <groupId>com.github.tensorai-co</groupId>
  <artifactId>tensorai-java</artifactId>
  <version>main-SNAPSHOT</version>
</dependency>
```

With Gradle:

```groovy
repositories { maven { url "https://jitpack.io" } }
dependencies { implementation "com.github.tensorai-co:tensorai-java:main-SNAPSHOT" }
```

Get a key from your TensorAI dashboard, then set it:

```bash
export TENSORAI_API_KEY="your-key"
```

## Ask a question

```java
import co.tensorai.*;

TensorAI client = TensorAI.create();

Response response = client.responses().create(new ResponseRequest("qwen3.5-9b", "Write a haiku about the sea."));
System.out.println(response.outputText());
```

## Stream the answer

```java
try (var events = client.responses().stream(new ResponseRequest("qwen3.5-9b", "Tell me a story."))) {
  events.forEach(event -> System.out.print(event.outputText()));
}
```

## Use any server

The API follows the OpenAI API specification, and so do engines such as [vLLM](https://docs.vllm.ai) and [llama.cpp](https://github.com/ggml-org/llama.cpp). Give the client an address, with any domain and port:

```java
TensorAI client = TensorAI.builder().baseUrl("http://localhost:8000/v1").build();
```

Or set `TENSORAI_BASE_URL`. A local engine needs no key. If you've set one, it's sent to that address, so only use servers you trust.

## What works

- **Responses**, with streaming, thinking, function calling, JSON and web search
- **Chat completions**, with streaming, thinking, function calling and JSON
- **The model list**

Failed requests give a `TensorAIException`, with a `status()` and a `code()`. An answer that breaks the specification is an error too, so you never get half of one. You can also change `timeout`, `maxRetries` and `header`, and send options that only your server has with `set`. The [docs](https://tensorai.co/docs) cover the rest.

It needs Java 11 or newer. It uses no other packages. It's TensorAI's own library, not a fork of OpenAI's, and it never reads your `OPENAI_` settings.

## Test

```bash
mvn test
```

To test against a real model, start one with vLLM. This needs Linux and an NVIDIA GPU:

```bash
pip install vllm
vllm serve Qwen/Qwen3.5-2B --max-model-len 8192 --reasoning-parser qwen3 --enable-auto-tool-choice --tool-call-parser qwen3_xml
```

On other computers, use llama.cpp:

```bash
llama-server -hf unsloth/Qwen3.5-2B-GGUF --port 8000 --jinja --ctx-size 32768 --reasoning-budget 400
```

Then, in another terminal:

```bash
TENSORAI_BASE_URL=http://localhost:8000/v1 mvn test -Dtest=EndToEndTest
```

The tests need Java 21.

## License

MIT
