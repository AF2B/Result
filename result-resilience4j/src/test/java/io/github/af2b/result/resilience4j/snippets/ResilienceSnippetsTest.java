package io.github.af2b.result.resilience4j.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.resilience4j.ResultCircuitBreakers;
import io.github.af2b.result.resilience4j.ResultRetries;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.time.Duration;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class ResilienceSnippetsTest {

  sealed interface QuoteError {
    record Timeout() implements QuoteError {}

    record UnknownPlan(String plan) implements QuoteError {}
  }

  private int calls;

  private Result<Integer, QuoteError> fetchQuote() {
    calls++;
    return calls == 1 ? Result.err(new QuoteError.Timeout()) : Result.ok(30_000);
  }

  @Test
  void retry() {
    // @start region="retry"
    RetryConfig config =
        ResultRetries.<Integer, QuoteError>retryingErrors(
            RetryConfig.custom().maxAttempts(3).waitDuration(Duration.ofMillis(200)).build(),
            error -> error instanceof QuoteError.Timeout);
    Supplier<Result<Integer, QuoteError>> quote =
        Retry.decorateSupplier(Retry.of("quotes", config), this::fetchQuote);
    // A timeout is tried again; an unknown plan is answered at once.
    // @end
    assertEquals(Result.ok(30_000), quote.get());
  }

  @Test
  void breaker() {
    // @start region="breaker"
    CircuitBreakerConfig config =
        ResultCircuitBreakers.<QuoteError>recordingErrors(
            CircuitBreakerConfig.ofDefaults(), error -> error instanceof QuoteError.Timeout);
    CircuitBreaker breaker = CircuitBreaker.of("quotes", config);
    Result<Integer, QuoteError> quote = breaker.executeSupplier(this::fetchQuote);
    // @end
    assertEquals(Result.err(new QuoteError.Timeout()), quote);
  }
}
