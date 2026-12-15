# Moving from exceptions

A code base that throws for expected failures can move to results one module at a time. This guide shows the edges where both meet.

## Start at the leaves

Change first the code that calls nothing of yours: a parser, a repository, a client of another service. Wrap what throws with `attempt`, naming the exception that means an expected failure, and let every other exception through:

```java
sealed interface ImportError {}
record Unreadable(String file) implements ImportError {}
record BadAmount(String text) implements ImportError {}

static Result<String, ImportError> readMovementFile(Path file) {
  return Result.attempt(IOException.class, () -> Files.readString(file))
      .mapError(thrown -> new Unreadable(file.getFileName().toString()));
}

static Result<Long, ImportError> parseCents(String text) {
  return Result.attempt(NumberFormatException.class, () -> Long.parseLong(text))
      .mapError(thrown -> new BadAmount(text));
}
```

## Throw again where callers still expect it

Callers that have not moved yet keep their contract: throw at the edge of the module that changed.

```java
static long centsOrThrow(String text) {
  return parseCents(text)
      .orElseThrow(error -> new IllegalArgumentException(error.toString()));
}
```

As the callers move, these adapters disappear.

## Keep the edges of the application

Frameworks still see what they expect. `result-spring`, `result-webflux` and `result-jaxrs` turn a returned error into a response; `result-spring-tx` rolls a transaction back on an error; `result-resilience4j` retries one; `result-grpc` and `result-graphql` answer calls with it. Exceptions that mean bugs keep reaching the handlers that log them.

## Watch the build

The checks of `result-errorprone` catch the mistakes of a code base in transition: `map` with a function that returns a result, a `default` branch that hides a missing case, a `Result<Void, E>` that can never succeed.
