# Chaining steps

Most work is a sequence: find something, check it, compute from it. Each step needs the one before it, and the first error ends the sequence. This page chains steps without a single `if`.

The example computes what a member owes for the first month of coverage. It finds the price of the plan, then charges only the days that are covered.

```java
import io.github.af2b.result.Result;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Map;

record Charge(String plan, long cents) {}

sealed interface ChargeError {}
record NoPrice(String plan) implements ChargeError {}
record InvalidDate(String text) implements ChargeError {}

static final Map<String, Long> PRICES =
    Map.of("BASIC", 45_000L, "PREMIUM", 120_000L);
```

## Start with steps that can fail

`ofNullable` turns a missing value into an error. `attempt` runs code that throws and captures only the exception you name; any other exception goes through, because it is a bug and not an expected error:

```java
static Result<Long, ChargeError> price(String plan) {
  return Result.ofNullable(PRICES.get(plan), () -> new NoPrice(plan));
}

static Result<LocalDate, ChargeError> date(String text) {
  return Result.attempt(DateTimeException.class, () -> LocalDate.parse(text))
      .mapError(thrown -> new InvalidDate(text));
}
```

## map and flatMap

Use `map` when the next step always succeeds, and `flatMap` when it can fail. Both skip the step when there is already an error:

```java
static Result<Charge, ChargeError> firstCharge(String plan, String startsOn) {
  return price(plan)
      .flatMap(cents -> date(startsOn).map(start -> proRata(cents, start)))
      .map(cents -> new Charge(plan, cents));
}

// Rounds down to a whole cent.
static long proRata(long cents, LocalDate start) {
  int coveredDays = start.lengthOfMonth() - start.getDayOfMonth() + 1;
  return Math.multiplyExact(cents, coveredDays) / start.lengthOfMonth();
}
```

```java
public static void main(String[] args) {
  System.out.println(firstCharge("BASIC", "2026-11-16"));
  System.out.println(firstCharge("GOLD", "2026-11-16"));
  System.out.println(firstCharge("BASIC", "2026-11-31"));
  System.out.println(firstCharge("GOLD", "2026-11-31"));
}
```

```text output
Ok[value=Charge[plan=BASIC, cents=22500]]
Err[error=NoPrice[plan=GOLD]]
Err[error=InvalidDate[text=2026-11-31]]
Err[error=NoPrice[plan=GOLD]]
```

The last call has two problems and reports the first, because a chain stops there. To report both, see [Keeping every error](keeping-every-error.md).

## The other links of a chain

| Method | What it does |
|---|---|
| `filter` | turns a success into an error when a check fails |
| `mapError` | changes the error, such as into the error type of your module |
| `mapErrorTo` | changes the error and widens its type to a sealed parent |
| `recover` | turns an error into a success, or only one case of a sealed error with `recover(NotFound.class, ...)` |
| `orElse` | tries another step that can fail, such as a second source |
| `peek`, `peekError` | looks at the value or the error, such as to log it, and passes it on |
| `context` | records which step was running when the error happened |

For example, look for a price in a second table, and say where the search failed:

```java
static Result<Long, String> priceIn(
    String table, Map<String, Long> prices, String plan) {
  return Result.ofNullable(prices.get(plan), () -> plan + " is not in " + table);
}

static Result<Long, String> priceAnywhere(String plan) {
  return priceIn("the current table", PRICES, plan)
      .orElse(missing -> priceIn("the archive", Map.of("LEGACY", 30_000L), plan));
}
```

Chains of steps that run on other threads are in [Asynchronous steps](asynchronous-steps.md).
