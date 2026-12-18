# Testing

```java
import io.github.af2b.result.Result;

sealed interface PriceError {}
record NoPrice(String plan) implements PriceError {}

static Result<Long, PriceError> price(String plan) {
  return plan.equals("BASIC") ? Result.ok(45_000L) : Result.err(new NoPrice(plan));
}
```

## AssertJ

Add `result-assertj` in the test scope and import `ResultAssert.assertThat` statically, next to the `assertThat` of AssertJ:

```java
static void checkPrices() {
  assertThat(price("BASIC")).isOk().hasValue(45_000L);
  assertThat(price("GOLD")).hasError(new NoPrice("GOLD"));
  assertThat(price("GOLD")).hasErrorInstanceOf(NoPrice.class);
  assertThat(price("GOLD"))
      .hasErrorSatisfying(
          NoPrice.class, noPrice -> assertThat(noPrice.plan()).isEqualTo("GOLD"));
  assertThat(price("GOLD")).extractingError().isEqualTo(new NoPrice("GOLD"));
  assertThat(price("GOLD").context("pricing the renewal")).hasRootError(new NoPrice("GOLD"));
  assertThat(price("GOLD").context("pricing the renewal"))
      .hasRootErrorSatisfying(
          NoPrice.class, noPrice -> assertThat(noPrice.plan()).isEqualTo("GOLD"));
}
```

`hasErrorInstanceOf` checks the case of a sealed interface of errors without comparing its fields, and the compiler rejects a type that is not a case of the error. `hasErrorSatisfying(NoPrice.class, ...)` checks the case too, then hands its fields to more assertions without a cast. `hasRootError` and `hasRootErrorSatisfying` check the error inside every `ErrorContext`, so a test does not repeat the steps that the code names. A failed check prints the whole result, so it shows the error that was not expected.

Results have value equality, so plain JUnit works too: `assertEquals(Result.err(new NoPrice("GOLD")), price("GOLD"))`.

## jqwik

Add `result-jqwik` in the test scope, and jqwik generates `@ForAll` parameters of type `Result`, `NonEmptyList`, `NonEmptySet`, `NonEmptyMap`, `ErrorContext` and `Partition`, such as a `Result<Member, ErrorContext<MemberError>>`:

```java
@Property
void swappingTwiceChangesNothing(@ForAll Result<Integer, String> result) {
  assertThat(result.swap().swap()).isEqualTo(result);
}
```

`ResultArbitraries` builds them explicitly, for `@Provide` methods.

## Catch mistakes in the compiler

`result-errorprone` adds checks to [Error Prone](https://errorprone.info):

| Check | Severity | Finds |
|---|---|---|
| `ResultOfVoid` | error | `Result<Void, E>`, which can never succeed; use `Unit` |
| `NestedResult` | warning | `map` or `ResultStages.map` with a function that returns a result; use `flatMap` |
| `ResultSwitchDefault` | warning | a `default` branch, or a pattern that matches every result, which hides a missing case |
| `IgnoredResult` | warning | a call of your code whose result is ignored, such as `members.save(member);`, `members.forEach(this::save)` or an ignored `CompletionStage` of a result, which loses its error |

Add it to the annotation processor path, next to Error Prone:

```xml
<path>
  <groupId>io.github.af2b</groupId>
  <artifactId>result-errorprone</artifactId>
  <version>8</version>
</path>
```

Error Prone also reports a result of the library that is ignored, because its package is annotated with `@CheckReturnValue`. `IgnoredResult` reports the other methods that return a result, unless they are annotated with `@CanIgnoreReturnValue`, the call is verified or stubbed through Mockito, or a test expects the call to throw, as in `assertThrows(NullPointerException.class, () -> members.save(null))`.
