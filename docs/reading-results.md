# Reading a result

A result is read once, at the place that knows what to do with both cases. This page shows each way to read one.

| You want to | Use |
|---|---|
| handle the success and each error | `switch` |
| turn both cases into one value | `fold` |
| use another value on an error | `getOrElse` |
| act on each case, without a value | `ifOkOrElse`, `ifOk`, `ifErr` |
| throw at the edge of the application | `orElseThrow` |
| drop the error on purpose | `toOptional`, `stream` |

The examples read the monthly price of a plan, in cents:

```java
import io.github.af2b.result.Result;
import java.util.List;
import java.util.Map;

sealed interface PriceError {}
record NoPrice(String plan) implements PriceError {}
record Expired(String plan, String since) implements PriceError {}

static final Map<String, Long> PRICES =
    Map.of("BASIC", 45_000L, "PREMIUM", 120_000L);

static Result<Long, PriceError> price(String plan) {
  return plan.equals("LEGACY")
      ? Result.err(new Expired(plan, "2025-12-31"))
      : Result.ofNullable(PRICES.get(plan), () -> new NoPrice(plan));
}
```

## switch

The patterns go into the error, so one `switch` handles everything. Leave out `default`: the compiler then reports every case that is missing.

```java
static String label(String plan) {
  return switch (price(plan)) {
    case Result.Ok(var cents) -> plan + " costs " + cents + " cents";
    case Result.Err(NoPrice(var unknown)) -> unknown + " has no price";
    case Result.Err(Expired(var old, var since)) -> old + " ended on " + since;
  };
}
```

## fold

`fold` takes one function per case. It suits errors that are all treated the same way:

```java
static String shortLabel(String plan) {
  return price(plan).fold(cents -> "from " + cents, error -> "on request");
}
```

## getOrElse

`getOrElse` gives the value, or computes one from the error:

```java
static long priceOrZero(String plan) {
  return price(plan).getOrElse(error -> 0L);
}
```

## ifOkOrElse

`ifOkOrElse` acts on each case and gives nothing back:

```java
static void print(String plan) {
  price(plan)
      .ifOkOrElse(
          System.out::println,
          error -> System.out.println("failed: " + error));
}
```

## orElseThrow

Code that still expects an exception gets one built from the error:

```java
static long priceOrThrow(String plan) {
  return price(plan)
      .orElseThrow(error -> new IllegalStateException(error.toString()));
}
```

## toOptional and stream

Both drop the error, so use them only where the reason does not matter. With `stream`, `flatMap` keeps the successes of a list:

```java
static List<Long> knownPrices(List<String> plans) {
  return plans.stream().map(plan -> price(plan)).flatMap(Result::stream).toList();
}
```

## All together

```java
public static void main(String[] args) {
  System.out.println(label("BASIC"));
  System.out.println(label("GOLD"));
  System.out.println(label("LEGACY"));
  System.out.println(shortLabel("GOLD"));
  System.out.println(priceOrZero("GOLD"));
  print("PREMIUM");
  print("GOLD");
  System.out.println(knownPrices(List.of("BASIC", "GOLD", "PREMIUM")));
}
```

```text output
BASIC costs 45000 cents
GOLD has no price
LEGACY ended on 2025-12-31
on request
0
120000
failed: NoPrice[plan=GOLD]
[45000, 120000]
```

A result that nobody reads is a bug. The package is annotated with `@CheckReturnValue`, so [Error Prone](testing.md#catch-mistakes-in-the-compiler) reports it.
