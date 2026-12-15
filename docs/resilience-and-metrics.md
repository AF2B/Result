# Retries and metrics

Resilience4j and Micrometer watch for exceptions. These modules make them see returned errors too.

## Retry on an error

`result-resilience4j` retries a step on the errors you choose, as on the exceptions it throws. Retry what may pass on a new attempt, not what will fail again:

```java
import io.github.af2b.result.Result;
import io.github.resilience4j.retry.Retry;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

sealed interface PriceError {}
record Unavailable() implements PriceError {}
record NoPrice(String plan) implements PriceError {}

static final Retry RETRY =
    Retry.of(
        "prices",
        ResultRetries.<Long, PriceError>retryingErrors(
            RetryConfig.custom()
                .maxAttempts(3)
                .waitDuration(Duration.ofMillis(10))
                .build(),
            error -> error instanceof Unavailable));

public static void main(String[] args) {
  var calls = new AtomicInteger();
  var price =
      Retry.decorateSupplier(
          RETRY,
          () ->
              calls.incrementAndGet() < 3
                  ? Result.<Long, PriceError>err(new Unavailable())
                  : Result.<Long, PriceError>ok(45_000L));

  System.out.println(price.get() + " after " + calls.get() + " calls");
}
```

```text output
Ok[value=45000] after 3 calls
```

`ResultCircuitBreakers.recordingErrors` does the same for a `CircuitBreakerConfig`. Each needs its own Resilience4j artifact, which the module does not bring.

## Count outcomes

`result-micrometer` counts the outcomes of a step:

```java
static Result<Long, PriceError> counted(
    MeterRegistry registry, Result<Long, PriceError> price) {
  return ResultMeter.<PriceError>of(registry, "price.lookup").record(price);
}
```

| Tag | Value |
|---|---|
| `outcome` | `success` or `error` |
| `error` | the name of an enum constant or the simple name of the error class, such as `NoPrice`; `none` on a success |

Every tag value becomes a time series, so name errors from a small, fixed set. A sealed interface already does that.

The [pre-invoice example](closing-a-pre-invoice.md) uses both modules together.
