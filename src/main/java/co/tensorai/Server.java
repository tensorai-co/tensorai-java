package co.tensorai;

import java.util.List;
import java.util.Map;

/** What oLLM says about itself and its computer. */
public final class Server extends JsonObject {
  Server(Map<String, Object> json) {
    super(json);
  }

  /** oLLM's version. */
  public String version() {
    return text("version");
  }

  /** When it was started, in Unix time. */
  public long startedAt() {
    return number("started_at");
  }

  /** The loaded model, or null. */
  public String model() {
    return text("model");
  }

  /** The GPU, or nothing if models run on the CPU. */
  public List<Device> devices() {
    return list("devices", Device::new);
  }

  /** The disk with the models. */
  public Disk disk() {
    return object("disk", Disk::new);
  }

  /** A GPU. */
  public static final class Device extends JsonObject {
    Device(Map<String, Object> json) {
      super(json);
    }

    /** Such as cuda:0. */
    public String id() {
      return text("id");
    }

    /** The card's name. */
    public String name() {
      return text("name");
    }

    /** All of its memory. */
    public long memoryBytes() {
      return number("memory_bytes");
    }

    /** What's free of it. */
    public long freeMemoryBytes() {
      return number("free_memory_bytes");
    }
  }

  /** The disk with the models. */
  public static final class Disk extends JsonObject {
    Disk(Map<String, Object> json) {
      super(json);
    }

    /** What's free. */
    public long freeBytes() {
      return number("free_bytes");
    }

    /** What the models take. */
    public long modelsBytes() {
      return number("models_bytes");
    }
  }
}
