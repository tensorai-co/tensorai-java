package co.tensorai;

import java.util.List;
import java.util.Map;

/** One model. Everything after {@link #ownedBy} is only there if the server is oLLM. */
public final class Model extends JsonObject {
  Model(Map<String, Object> json) {
    super(json);
  }

  /** The name to use in requests, such as qwen3.5:4b@q4_k_m. */
  public String id() {
    return text("id");
  }

  /** When it was added, in Unix time. */
  public long created() {
    return number("created");
  }

  /** Who made or runs it. */
  public String ownedBy() {
    return text("owned_by");
  }

  /** available, queued, downloading, failed, downloaded, loading or loaded. It's null if the server doesn't say. */
  public String status() {
    return text("status");
  }

  /** How much is downloaded, in percent. */
  public int progress() {
    return (int) number("progress");
  }

  /** Why the last download or loading failed, or null. */
  public String error() {
    return text("error");
  }

  /** The size of the download. */
  public long bytes() {
    return number("bytes");
  }

  /** How much of it is there. */
  public long downloadedBytes() {
    return number("downloaded_bytes");
  }

  /** What its weights take on the GPU. */
  public long memoryBytes() {
    return number("memory_bytes");
  }

  /** The versions it comes in. */
  public List<String> versions() {
    return texts("versions");
  }

  /** What it can do, such as "tools" and "reasoning". */
  public List<String> capabilities() {
    return texts("capabilities");
  }

  /** What it reads and writes. */
  public Architecture architecture() {
    Architecture architecture = object("architecture", Architecture::new);
    return architecture == null ? new Architecture(Map.of()) : architecture;
  }

  /** What a model reads and writes, such as "text" and "image". */
  public static final class Architecture extends JsonObject {
    Architecture(Map<String, Object> json) {
      super(json);
    }

    /** What it reads. */
    public List<String> inputModalities() {
      return texts("input_modalities");
    }

    /** What it writes. */
    public List<String> outputModalities() {
      return texts("output_modalities");
    }
  }
}
