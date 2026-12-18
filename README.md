# Result

[![Maven Central](https://img.shields.io/maven-central/v/io.github.af2b/result)](https://central.sonatype.com/artifact/io.github.af2b/result)
[![CI](https://github.com/AF2B/Result/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/AF2B/Result/actions/workflows/ci.yml)
[![Javadoc](https://javadoc.io/badge2/io.github.af2b/result/javadoc.svg)](https://javadoc.io/doc/io.github.af2b/result)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/AF2B/Result/badge)](https://scorecard.dev/viewer/?uri=github.com/AF2B/Result)

`Result<T, E>` for Java 21: success or error as a value, matched exhaustively. Add a new error, and every place that does not handle it stops compiling. The core has no runtime dependencies.

**[af2b.github.io/Result](https://af2b.github.io/Result/)** has the guides, with a search.

```java
sealed interface AgeError {}
record NotANumber(String text) implements AgeError {}
record Negative(int value) implements AgeError {}

static Result<Integer, AgeError> parseAge(String text) {
  return Result.attempt(NumberFormatException.class, () -> Integer.parseInt(text))
      .mapErrorTo(AgeError.class, thrown -> new NotANumber(text))
      .filter(age -> age >= 0, Negative::new);
}

static String describe(String text) {
  return switch (parseAge(text)) {
    case Result.Ok(var age) -> "age " + age;
    case Result.Err(NotANumber(var input)) -> "not a number: " + input;
    case Result.Err(Negative(var value)) -> "negative: " + value;
  };
}

public static void main(String[] args) {
  System.out.println(describe("42"));
  System.out.println(describe("-1"));
  System.out.println(describe("forty"));
}
```

```text output
age 42
negative: -1
not a number: forty
```

## Install

Maven:

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result</artifactId>
  <version>9</version>
</dependency>
```

Gradle:

```kotlin
implementation("io.github.af2b:result:9")
```

Each integration, such as `result-spring-boot` or `result-jackson3`, is an artifact of its own with the same group and version. [Modules](docs/modules.md) lists them all and the guide of each.

## Keep every error

Validate the fields of a form and report all the mistakes, not only the first:

```java
record Ages(int holder, int dependent) {}

static Result<Ages, NonEmptyList<AgeError>> parseBoth(
    String holder, String dependent) {
  return Result.zipAll(parseAge(holder), parseAge(dependent), Ages::new);
}
```

`traverseAll` does the same for a list or a stream, such as the lines of a file. See [Keeping every error](docs/keeping-every-error.md).

## Return it from a controller

With `result-spring-boot`, a Spring Boot controller returns the result itself. A success answers its value, and an error answers an RFC 9457 problem detail:

```java
@GetMapping("/ages/{text}")
Result<Integer, AgeError> age(@PathVariable("text") String text) {
  return parseAge(text);
}
```

The [Spring Boot guide](docs/spring-boot.md) builds an API and shows what its clients get.

## Guides

Start with [Getting started](docs/getting-started.md), or pick a page from [all the guides](docs/README.md):

| Learn | Connect | Look up |
|---|---|---|
| [Reading a result](docs/reading-results.md) | [Spring Boot](docs/spring-boot.md) | [Modules](docs/modules.md) |
| [Chaining steps](docs/chaining-steps.md) | [Jakarta REST](docs/jakarta-rest.md) | [Operations](docs/operations.md) |
| [Keeping every error](docs/keeping-every-error.md) | [JSON](docs/json.md) | [Performance](docs/performance.md) |
| [Designing errors](docs/designing-errors.md) | [Kotlin](docs/kotlin.md) | [Versions and compatibility](docs/compatibility.md) |
| [Asynchronous steps](docs/asynchronous-steps.md) | [gRPC and GraphQL](docs/grpc-and-graphql.md) | [Javadoc](https://javadoc.io/doc/io.github.af2b/result) |
| [Moving from exceptions](docs/moving-from-exceptions.md) | [Retries and metrics](docs/resilience-and-metrics.md) | [Changelog](CHANGELOG.md) |
| [Closing a pre-invoice](docs/closing-a-pre-invoice.md) | [Testing](docs/testing.md) | |
| | [HTTP clients](docs/http-clients.md) | |
| | [Javalin](docs/javalin.md) | |
| | [Kafka](docs/kafka.md) | |
| | [Spring Batch](docs/batch.md) | |
| | [Logging](docs/logging.md) | |
| | [Validation and Vavr](docs/validation-and-vavr.md) | |

`make check` compiles the Java examples of this file and of the guides, and runs the ones that show an output.

## Versions

Versions are whole numbers: v1, v2, v3. A new version keeps code written against the one before it working, and every build checks that with japicmp. A break is announced and deprecated first. [Versions and compatibility](docs/compatibility.md) has the policy and the oldest supported version of each library.

## Contributing

`make` lists the commands, and [CONTRIBUTING.md](CONTRIBUTING.md) explains the rules. Report vulnerabilities as described in [SECURITY.md](SECURITY.md).

## License

MIT. See [LICENSE](LICENSE).
