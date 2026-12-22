package co.tensorai;

import java.util.Map;

/** What every failed request throws. */
public class TensorAIException extends RuntimeException {
  private static final long serialVersionUID = 1;
  private final String code;
  private final int status;
  private final String param;

  TensorAIException(String message, String code, int status, String param, Throwable cause) {
    super(status == 0 ? message : message + " (status " + status + ")", cause);
    this.code = code;
    this.status = status;
    this.param = param;
  }

  TensorAIException(String message, String code) {
    this(message, code, 0, null, null);
  }

  /** Such as "rate_limit_exceeded", or null. */
  public String code() {
    return code;
  }

  /** The HTTP status, or 0 if the server didn't answer with an error. */
  public int status() {
    return status;
  }

  /** The option at fault, or null. */
  public String param() {
    return param;
  }

  /** Reads the error that a server sent. */
  static TensorAIException from(Object error, int status) {
    Map<?, ?> fields = error instanceof Map ? (Map<?, ?>) error : Map.of("message", String.valueOf(error));
    String message = text(fields.get("message"));
    return new TensorAIException(message == null || message.isEmpty() ? "The request failed." : message, text(fields.get("code")), status, text(fields.get("param")), null);
  }

  static TensorAIException fromStatus(int status, String body) {
    try {
      Object json = Json.parse(body);
      if (json instanceof Map && ((Map<?, ?>) json).get("error") != null) return from(((Map<?, ?>) json).get("error"), status);
    } catch (IllegalArgumentException e) {
      // Then the text itself is the best there is.
    }
    return from(body.substring(0, Math.min(body.length(), 300)).trim(), status);
  }

  static TensorAIException broken(Throwable cause) {
    String reason = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    return new TensorAIException("The connection failed: " + reason, "connection_failed", 0, null, cause);
  }

  static TensorAIException invalid(String problem) {
    return new TensorAIException("The answer doesn't follow the OpenAI API specification: " + problem + ".", "invalid_response");
  }

  private static String text(Object value) {
    return value == null ? null : value.toString();
  }
}
