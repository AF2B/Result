package io.github.af2b.result.spring.kafka;

import java.io.Serial;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Says that a listener returned an error, so that the error handler of the container can send the
 * record to a dead-letter topic. An error is an expected outcome, so the exception has no stack
 * trace, and its message names the type of the error only: the error may hold personal data that a
 * message would spread to logs.
 *
 * @since 9
 */
public final class ErrorResultException extends RuntimeException {

  @Serial private static final long serialVersionUID = 1L;

  // The error is for the error handler of this process; it is not serialized.
  private final transient Object error;

  /**
   * Wraps an error.
   *
   * @param error the error that the listener returned
   */
  public ErrorResultException(Object error) {
    super(
        "The listener returned an error of type "
            + Objects.requireNonNull(error, "error").getClass().getName(),
        null,
        false,
        false);
    this.error = error;
  }

  /**
   * The error that the listener returned.
   *
   * @return the error
   */
  public Object error() {
    return error;
  }

  /**
   * Finds the error that a listener returned in an exception or its causes, as the container wraps
   * it in a {@code ListenerExecutionFailedException}.
   *
   * @param exception the exception that the error handler received, or {@code null}
   * @return the error, or empty when the exception does not come from an error
   */
  public static Optional<Object> errorOf(@Nullable Throwable exception) {
    for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
      if (cause instanceof ErrorResultException result) {
        return Optional.of(result.error());
      }
    }
    return Optional.empty();
  }
}
