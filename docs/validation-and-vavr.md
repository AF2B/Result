# Jakarta Validation and Vavr

## Jakarta Validation

`result-validation` gives the violations of a bean as a result. They are sorted by property path, so the same bean always gives the same list:

```java
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import io.vavr.control.Validation;

record Enrollment(@NotBlank String memberId, @Min(0) int dependents) {}

static Result<Enrollment, NonEmptyList<String>> check(
    Validator validator, Enrollment enrollment) {
  return BeanValidation.validate(validator, enrollment)
      .mapError(
          violations ->
              violations.map(
                  violation ->
                      violation.getPropertyPath() + " " + violation.getMessage()));
}
```

To check fields without annotations, see [Keeping every error](keeping-every-error.md).

## Vavr

`result-vavr` converts to and from `Either`, `Try` and `Validation`. Use it to call code written with Vavr, or to move away from it one module at a time:

```java
static Either<String, Integer> toVavr(Result<Integer, String> result) {
  return VavrResults.toEither(result);
}

static Result<Integer, Throwable> fromVavr(Try<Integer> attempt) {
  return VavrResults.fromTry(attempt);
}
```

`Validation.combine(...).ap(...)` keeps every error in a `Seq`. `fromCombined` turns it into a result that keeps every error in a `NonEmptyList`, as `zipAll` gives, and `toCombined` goes back:

```java
record Member(String id, String plan) {}

static Validation<String, String> memberId(String id) {
  return id.isBlank() ? Validation.invalid("id is required") : Validation.valid(id);
}

static Validation<String, String> plan(String plan) {
  return plan.equals("BASIC") ? Validation.valid(plan) : Validation.invalid("no plan " + plan);
}

static Result<Member, NonEmptyList<String>> member(String id, String plan) {
  return VavrResults.fromCombined(
      Validation.combine(memberId(id), plan(plan)).ap(Member::new));
}
```
