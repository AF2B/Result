package io.github.af2b.result.resilience4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.af2b.result.Result;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.junit.jupiter.api.Test;

class ResultCircuitBreakersTest {

  private static final int WINDOW = 2;
  private static final CircuitBreakerConfig BASE =
      CircuitBreakerConfig.custom()
          .slidingWindowSize(WINDOW)
          .minimumNumberOfCalls(WINDOW)
          .failureRateThreshold(50)
          .build();

  enum Failure {
    TIMEOUT,
    REJECTED
  }

  private static CircuitBreaker.State after(CircuitBreakerConfig config, Object... answers) {
    var breaker = CircuitBreaker.of("dependency", config);
    for (Object answer : answers) {
      breaker.executeSupplier(() -> answer);
    }
    return breaker.getState();
  }

  @Test
  void opensOnErrors() {
    var config = ResultCircuitBreakers.recordingErrors(BASE);
    assertEquals(
        CircuitBreaker.State.OPEN,
        after(config, Result.err(Failure.TIMEOUT), Result.err(Failure.REJECTED)));
    assertEquals(CircuitBreaker.State.CLOSED, after(config, Result.ok("a"), Result.ok("b")));
    assertEquals(CircuitBreaker.State.CLOSED, after(config, "a", "b"));
  }

  @Test
  void countsOnlyTheErrorsAsked() {
    CircuitBreakerConfig config =
        ResultCircuitBreakers.<Failure>recordingErrors(BASE, failure -> failure == Failure.TIMEOUT);
    assertEquals(
        CircuitBreaker.State.OPEN,
        after(config, Result.err(Failure.TIMEOUT), Result.err(Failure.TIMEOUT)));
    assertEquals(
        CircuitBreaker.State.CLOSED,
        after(config, Result.err(Failure.REJECTED), Result.err(Failure.REJECTED)));
  }

  @Test
  void keepsTheBaseSettings() {
    assertEquals(WINDOW, ResultCircuitBreakers.recordingErrors(BASE).getSlidingWindowSize());
  }

  @Test
  void rejectsNull() {
    assertThrows(NullPointerException.class, () -> ResultCircuitBreakers.recordingErrors(null));
    assertThrows(
        NullPointerException.class, () -> ResultCircuitBreakers.recordingErrors(BASE, null));
  }
}
