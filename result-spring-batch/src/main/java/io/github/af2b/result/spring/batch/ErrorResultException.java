package io.github.af2b.result.spring.batch;

import java.io.Serial;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Says that an item processor returned an error, so that a fault-tolerant step can skip the item.
 * An error is an expected outcome, so the exception has no stack trace, and its message names the
 * type of the error only: the error may hold personal data that a message would spread to logs.
 *
 * @since 9
 */
public final class ErrorResultException extends RuntimeException {

  @Serial private static final long serialVersionUID = 1L;

  // The error is for the listeners of this process; it is not serialized.
  private final transient Object error;

  /**
   * Wraps an error.
   *
   * @param error the error that the processor returned
   */
  public ErrorResultException(Object error) {
    super(
        "The processor returned an error of type "
            + Objects.requireNonNull(error, "error").getClass().getName(),
        null,
        false,
        false);
    this.error = error;
  }

  /**
   * The error that the processor returned.
   *
   * @return the error
   */
  public Object error() {
    return error;
  }

  /**
   * Finds the error that a processor returned in an exception or its causes.
   *
   * @param exception the exception that a listener received, or {@code null}
   * @return the error, or empty when the exception does not come from an error
   */
  // The nullness annotation is optional at run time, so its module is not re-exported.
  @SuppressWarnings("exports")
  public static Optional<Object> errorOf(@Nullable Throwable exception) {
    for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
      if (cause instanceof ErrorResultException result) {
        return Optional.of(result.error());
      }
    }
    return Optional.empty();
  }
}
