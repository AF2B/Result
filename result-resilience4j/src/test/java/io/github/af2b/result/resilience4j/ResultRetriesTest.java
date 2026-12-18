package io.github.af2b.result.resilience4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.af2b.result.Result;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class ResultRetriesTest {

  private static final int ATTEMPTS = 3;
  private static final RetryConfig BASE =
      RetryConfig.custom().maxAttempts(ATTEMPTS).waitDuration(Duration.ZERO).build();

  enum Failure {
    TIMEOUT,
    REJECTED
  }

  // Answers with the given results in order, and counts the calls.
  private static final class Step implements Supplier<Result<String, Failure>> {
    private final Queue<Result<String, Failure>> answers;
    private int calls;

    Step(List<Result<String, Failure>> answers) {
      this.answers = new ArrayDeque<>(answers);
    }

    @Override
    public Result<String, Failure> get() {
      calls++;
      return answers.remove();
    }
  }

  private static Result<String, Failure> run(RetryConfig config, Step step) {
    return Retry.decorateSupplier(Retry.of("step", config), step).get();
  }

  @Test
  void retriesUntilASuccess() {
    var step =
        new Step(
            List.of(Result.err(Failure.TIMEOUT), Result.err(Failure.REJECTED), Result.ok("a")));
    assertEquals(Result.ok("a"), run(ResultRetries.retryingErrors(BASE), step));
    assertEquals(ATTEMPTS, step.calls);
  }

  @Test
  void givesTheLastErrorWhenTheAttemptsRunOut() {
    var step =
        new Step(
            List.of(
                Result.err(Failure.TIMEOUT),
                Result.err(Failure.TIMEOUT),
                Result.err(Failure.TIMEOUT)));
    assertEquals(Result.err(Failure.TIMEOUT), run(ResultRetries.retryingErrors(BASE), step));
    assertEquals(ATTEMPTS, step.calls);
  }

  @Test
  void givesOtherErrorsAtOnce() {
    var step =
        new Step(
            List.of(Result.err(Failure.TIMEOUT), Result.err(Failure.REJECTED), Result.ok("a")));
    RetryConfig config =
        ResultRetries.<String, Failure>retryingErrors(BASE, failure -> failure == Failure.TIMEOUT);
    assertEquals(Result.err(Failure.REJECTED), run(config, step));
    assertEquals(2, step.calls);
  }

  @Test
  void keepsTheBaseSettings() {
    RetryConfig config = ResultRetries.retryingErrors(BASE);
    assertEquals(ATTEMPTS, config.getMaxAttempts());
  }

  @Test
  void leavesASuccessAlone() {
    var step = new Step(List.of(Result.ok("a")));
    assertEquals(Result.ok("a"), run(ResultRetries.retryingErrors(BASE), step));
    assertEquals(1, step.calls);
  }

  @Test
  void rejectsNull() {
    assertThrows(NullPointerException.class, () -> ResultRetries.retryingErrors(null));
    assertThrows(NullPointerException.class, () -> ResultRetries.retryingErrors(BASE, null));
  }

  @Test
  void aStepThatReturnsNoResultRunsOnce() {
    var retry = Retry.of("quotes", ResultRetries.retryingErrors(BASE));
    int[] calls = {0};
    Supplier<String> plain =
        () -> {
          calls[0]++;
          return "quote";
        };

    assertEquals("quote", Retry.decorateSupplier(retry, plain).get());
    assertEquals(1, calls[0]);
  }
}
