# Closing a pre-invoice

A pre-invoice is the draft of a monthly invoice: one line per member, checked before the invoice is issued. This example closes one. It finds the price of every plan, retries a price table that does not answer, adds the lines and counts the outcome.

The code is in [`examples/`](../examples) with its tests. Run it with `make examples`.

## The errors

Four things can stop the closing, and each is a record:

```java from=examples/src/main/java/io/github/af2b/result/examples/billing/BillingError.java
  /** The price table did not answer; a new attempt may succeed. */
  record PriceTableUnavailable() implements BillingError {}

  /** The total does not fit in a long number of cents. */
  record AmountOverflow() implements BillingError {}

  /** The contract has no member to bill. */
  record NoMembers() implements BillingError {}
```

The fourth, `UnknownPlan`, carries the plan that has no price.

## Money that cannot overflow in silence

The billing period is a `YearMonth`, never a string. Amounts are whole cents. `plus` gives a result, so a sum that does not fit is an error of the billing and not a negative invoice:

```java from=examples/src/main/java/io/github/af2b/result/examples/billing/Cents.java
  public Result<Cents, BillingError> plus(Cents other) {
    long sum = value + other.value;
    // Both are never negative: the sum overflows exactly when it wraps below zero.
    return sum < 0 ? Result.err(new BillingError.AmountOverflow()) : Result.ok(new Cents(sum));
  }
```

## The closing

`close` reads from top to bottom: there is at least one member, every member has a price, the lines add up. The first error skips the rest:

```java from=examples/src/main/java/io/github/af2b/result/examples/billing/PreInvoiceClosing.java
  public Result<PreInvoice, ErrorContext<BillingError>> close(
      YearMonth period, List<Member> members) {
    Result<PreInvoice, BillingError> closed =
        NonEmptyList.<Member>from(members)
            .map(Result::<NonEmptyList<Member>, BillingError>ok)
            .orElseGet(() -> Result.err(new BillingError.NoMembers()))
            .flatMap(billed -> Result.traverse(billed.toList(), this::line))
            .flatMap(lines -> preInvoice(period, lines));
    return closings.record(closed).context(() -> "closing period " + period);
  }
```

The last line does two things. `record` counts the outcome in Micrometer, and `context` notes which period was closing, so the error says where it happened without a stack trace.

## Retry only what may pass

A price table that does not answer is worth another attempt. A plan that does not exist is not:

```java from=examples/src/main/java/io/github/af2b/result/examples/billing/Main.java
    var retry =
        Retry.of(
            "prices",
            ResultRetries.<Cents, BillingError>retryingErrors(
                RetryConfig.custom().maxAttempts(ATTEMPTS).waitDuration(Duration.ZERO).build(),
                error -> error instanceof BillingError.PriceTableUnavailable));
```

## What it prints

The example closes November, then tries December with a member whose plan has no price. The second closing prints:

```text
closing period 2026-12: UnknownPlan[plan=GOLD]
```

## Test the errors too

Errors are values, so a test compares them like any other value:

```java from=examples/src/test/java/io/github/af2b/result/examples/billing/PreInvoiceClosingTest.java
  @Test
  void saysWhereAnUnknownPlanStoppedTheClosing() {
    var closed =
        closing(plan -> Result.err(new BillingError.UnknownPlan(plan)))
            .close(DECEMBER, List.of(new Member("M-1", "GOLD")));
    assertEquals(
        Result.err(ErrorContext.of(new BillingError.UnknownPlan("GOLD"), "closing period 2026-12")),
        closed);
    assertEquals(1, closings("error", "UnknownPlan"));
  }
```
