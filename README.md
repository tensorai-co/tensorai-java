# TensorAI Java

The Java library for [oLLM](https://github.com/tensorai-co/ollm), TensorAI's server for open models. Ask models, and download, load and delete them, on your own server.

> **Coming soon:** the TensorAI platform, where we run the models for you, serverless or on dedicated GPUs. This library will work with it too. Today, it works with oLLM on your own server.

## What you need

- **A Linux server with at least one GPU.** More GPU memory means larger models. oLLM lists the [supported GPUs](https://github.com/tensorai-co/ollm#install).
- **Java 11 or newer**, on the computer that runs your code. That can be a different one.

## Get started

**1. Install oLLM** on the server, and download a model:

```bash
curl -fsSL https://tensorai-co.github.io/ollm/install.sh | sh
ollm add gemma4:e4b
```

This model takes 16 GB of GPU memory. For a smaller GPU, add `gemma4:e4b@q4_0`. The code below stays the same.

**2. Make an API key**, and start the server:

```bash
ollm key add my-app --scopes all
ollm serve
```

The key is shown once. With `all`, it can do everything in this README, and that includes deleting models. For an app that only asks questions, leave out `--scopes all`.

**3. Add the library** to your project, and set the key. It isn't on Maven Central yet, so this gets it from GitHub through [JitPack](https://jitpack.io). With Maven:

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

Then the key:

```bash
export TENSORAI_API_KEY="sk-ollm-..."
```

**4. Ask a question:**

```java
import co.tensorai.*;

TensorAI client = TensorAI.create();

Response response = client.responses().create(new ResponseRequest("gemma4:e4b", "Write a haiku about the sea."));
System.out.println(response.outputText());
```

Some models, such as `qwen3.5:4b`, think before they answer, and that can take a minute. `.effort("none")` turns it off for a quick answer, and `high` makes it think as long as it needs.

## Use a server somewhere else

The client looks for oLLM on the same computer, at `http://localhost:8000/v1`. For another one, set `TENSORAI_BASE_URL`, or give the client the address:

```java
TensorAI client = TensorAI.builder().baseUrl("https://gpu.example.com/v1").build();
```

The server has to listen on the network for that. oLLM's README shows how, [with HTTPS](https://github.com/tensorai-co/ollm#https), so that nobody can read your key on the way.

## Stream the answer

```java
try (var events = client.responses().stream(new ResponseRequest("gemma4:e4b", "Tell me a story."))) {
  events.forEach(event -> System.out.print(event.outputText()));
}
```

## Show it a picture

Models that can read pictures take PNG, JPEG, WebP and GIF files:

```java
String picture = TensorAI.imageUrl(Files.readAllBytes(Path.of("cat.jpg")));
Response response = client.responses().create(new ResponseRequest("gemma4:e4b", List.of(Item.user("What is this?", picture))));
```

In a chat, it's `Message.user("What is this?", picture)`.

## Manage models

Download a model, and follow the progress:

```java
client.models().download("qwen3.5:4b");
client.models().watch("qwen3.5:4b").forEach(model -> System.out.println(model.status() + " " + model.progress() + " %"));
```

| | |
|---|---|
| `models().list()` | The models that requests can use |
| `models().list(true, null)` | All models that oLLM has. `list(true, "tools")` shows only those that can do something |
| `models().get(id)` | One model, with its status, size and what it can do |
| `models().download(id)` | Starts a download, which goes on without you |
| `models().watch(id)` | Follows a download or a load until it's done |
| `models().load(id)` | Puts a model on the GPU, in place of the one that's there. You don't have to: `ollm serve` loads what a request needs |
| `models().unload(id)` | Frees the GPU |
| `models().delete(id)` | Deletes a model, or stops its download |
| `server()` | oLLM's version, the GPU and the disk |

## What works

- **Responses**, with streaming, thinking, function calling, JSON and pictures
- **Chat completions**, with the same
- **Models**: list, download, watch, load, unload and delete

Responses, chat completions and the model list follow the OpenAI API specification, so they also work with any other server that does. Your key is sent to the address you set, so only use servers you trust. Web search is in the library as well, but oLLM can't search the web.

Failed requests give a `TensorAIException`, with a `status()` and a `code()`. If a key may not do something, the status is 403 and the message names the scope that's missing. An answer that breaks the specification is an error too, so you never get half of one. You can also change `timeout`, `maxRetries` and `header`, and send options that only your server has with `set`.

It uses no other packages. It's TensorAI's own library, not a fork of OpenAI's, and it never reads your `OPENAI_` settings.

## Test

```bash
mvn test
```

To test against a real model, start oLLM and set its address. A key needs the scope `all` here:

```bash
TENSORAI_BASE_URL=http://localhost:8000/v1 mvn test -Dtest=EndToEndTest
```

This loads and unloads the first model of the server, so don't use one that others need. The tests need Java 21.

## License

MIT
