package io.github.af2b.result.resilience4j;

import io.github.af2b.result.Result;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Circuit breaker configurations that count a step that returns an error as a failure, so that a
 * dependency that keeps answering with errors opens the breaker as one that keeps throwing would:
 *
 * {@snippet class=io.github.af2b.result.resilience4j.snippets.ResilienceSnippetsTest
 * region=breaker}
 *
 * <p>The configuration replaces the result predicate of the base, if it had one, and keeps its
 * other settings. Give it only to steps whose error is an {@code E}: Java does not check that at
 * run time, and the predicate fails with a {@code ClassCastException} on an error of another type.
 *
 * @since 7
 */
public final class ResultCircuitBreakers {

  private ResultCircuitBreakers() {}

  /**
   * Counts every error as a failure.
   *
   * @param base the settings to keep, such as the failure rate that opens the breaker
   * @return the configuration
   */
  public static CircuitBreakerConfig recordingErrors(CircuitBreakerConfig base) {
    return recordingErrors(base, error -> true);
  }

  /**
   * Counts as a failure the errors that say the dependency is unwell, such as a timeout; other
   * errors, such as a rejected input, count as successes.
   *
   * @param base the settings to keep, such as the failure rate that opens the breaker
   * @param recorded tells which errors to count as failures
   * @param <E> type of the errors
   * @return the configuration
   */
  public static <E> CircuitBreakerConfig recordingErrors(
      CircuitBreakerConfig base, Predicate<? super E> recorded) {
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(recorded, "recorded");
    Predicate<Result<Object, E>> isRecorded = ResultPredicates.isError(recorded);
    return CircuitBreakerConfig.from(base)
        .recordResult(
            value -> value instanceof Result<?, ?> result && isRecorded.test(widened(result)))
        .build();
  }

  // The predicate reads only the error, which the caller declared to be an E.
  @SuppressWarnings("unchecked")
  private static <E> Result<Object, E> widened(Result<?, ?> result) {
    return (Result<Object, E>) result;
  }
}
