# Jakarta Validation and Vavr

## Jakarta Validation

`result-validation` gives the violations of a bean as a result. They are sorted by property path, so the same bean always gives the same list:

```java
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;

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
