package io.github.af2b.result.resilience4j;

import io.github.af2b.result.Result;
import io.github.resilience4j.retry.RetryConfig;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Retry configurations that retry a step while it returns an error. Once the attempts run out, the
 * retry gives the last result, the error included, unless the configuration asks it to fail
 * instead:
 *
 * {@snippet class=io.github.af2b.result.resilience4j.snippets.ResilienceSnippetsTest region=retry}
 *
 * <p>The configuration replaces the result predicate of the base, if it had one, and keeps its
 * other settings. Give it only to steps whose error is an {@code E}: Java does not check that at
 * run time, and the predicate fails with a {@code ClassCastException} on an error of another type.
 * A step that returns something other than a result is never retried.
 *
 * @since 7
 */
public final class ResultRetries {

  private ResultRetries() {}

  /**
   * Retries a step while it returns any error.
   *
   * @param base the settings to keep, such as the number of attempts and the wait between them
   * @return the configuration
   */
  public static RetryConfig retryingErrors(RetryConfig base) {
    return ResultRetries.<Object, Object>retryingErrors(base, error -> true);
  }

  /**
   * Retries a step while it returns an error that may pass on a new attempt, such as a timeout;
   * other errors are given at once.
   *
   * @param base the settings to keep, such as the number of attempts and the wait between them
   * @param retryable tells which errors to retry
   * @param <T> type of the values
   * @param <E> type of the errors
   * @return the configuration
   */
  public static <T, E> RetryConfig retryingErrors(
      RetryConfig base, Predicate<? super E> retryable) {
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(retryable, "retryable");
    Predicate<Result<T, E>> isRetried = ResultPredicates.isError(retryable);
    // A retry may also decorate a step that returns something else, which is never retried.
    return RetryConfig.<Object>from(base)
        .retryOnResult(
            value -> value instanceof Result<?, ?> result && isRetried.test(widened(result)))
        .build();
  }

  // The predicate reads only the error, which the caller declared to be an E.
  @SuppressWarnings("unchecked")
  private static <T, E> Result<T, E> widened(Result<?, ?> result) {
    return (Result<T, E>) result;
  }
}
