# Designing errors

An error type is part of the API of a module: callers match on it, and the compiler checks that they handle every case. This guide shows how to shape one.

## One sealed type per module

Give each module one sealed interface, with a record per way the operation can fail. Name the failure, not the reaction to it:

```java
sealed interface PlanError {}
record UnknownPlan(String code) implements PlanError {}
record PlanClosed(String code, String closedOn) implements PlanError {}

static Result<String, PlanError> findPlan(Map<String, String> plans, String code) {
  return Result.ofNullable(plans.get(code), () -> new UnknownPlan(code));
}
```

A caller handles every case without a `default`, so a new case breaks its build until it is handled:

```java
static String describePlanError(PlanError error) {
  return switch (error) {
    case UnknownPlan(var code) -> "no plan " + code;
    case PlanClosed(var code, var closedOn) ->
        "plan " + code + " closed on " + closedOn;
  };
}
```

`result-errorprone` reports a `default` branch in a `switch` over a result, which would hide the same mistake.

## Carry what the caller acts on

A record carries the data a caller needs to react: the code that was not found, the limit that was crossed. It does not carry a message for people; the edge of the application writes that, in the language of its users. Keep personal data out of errors that reach logs or clients: an identifier is enough to find the rest.

## Translate at the boundary of a module

When a module calls another, turn the errors of the callee into its own, so its callers depend on one type:

```java
sealed interface QuoteError {}
record NoSuchPlan(String code) implements QuoteError {}
record PlanNotSold(String code) implements QuoteError {}

static Result<String, QuoteError> planForQuote(
    Map<String, String> plans, String code) {
  return findPlan(plans, code)
      .mapError(
          error ->
              switch (error) {
                case UnknownPlan(var unknown) -> new NoSuchPlan(unknown);
                case PlanClosed(var closed, var on) -> new PlanNotSold(closed);
              });
}
```

`mapErrorTo(QuoteError.class, ...)` reads better when the callee's error is already a case of the wider type.

## Recover from one case

When only one case has a fallback, recover from that case and keep the others as errors. A plan that does not exist falls back to the basic plan, while a closed plan stays an error the caller handles:

```java
static Result<String, PlanError> planOrBasic(Map<String, String> plans, String code) {
  return findPlan(plans, code).recover(UnknownPlan.class, unknown -> "BASIC");
}
```

`ResultStages.recover(stage, UnknownPlan.class, ...)` does the same once a stage completes, and `hasErrorSatisfying(PlanClosed.class, ...)` of `result-assertj` checks the fields of one case in a test.

## Say where it happened

An error says what went wrong; `context` adds where, without the cost of a stack trace:

```java
static Result<String, ErrorContext<PlanError>> planOfMember(
    Map<String, String> plans, String code) {
  return findPlan(plans, code)
      .context("reading the plan of the member")
      .mapError(error -> error.within("closing the pre-invoice"));
}
```

`describe()` gives `closing the pre-invoice: reading the plan of the member: UnknownPlan[code=GOLD]` for logs, and `error()` keeps the `PlanError` for code that matches on it.

Calling `context` again on a result that has one nests the contexts. Code that tells errors apart by their class, such as a mapper of your own, reads `ErrorContext.rootOf(error)`: the error inside every context. The mappers, meters and logs of the integrations do the same.

## Keep every error when the steps are independent

Stop at the first error when a step needs the one before it. When the steps do not depend on each other, such as the fields of a form, keep every error so the user fixes them all at once: `zipAll`, `traverseAll` and `sequenceAll` give a `NonEmptyList` of errors.
