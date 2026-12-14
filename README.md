# Result

[![Maven Central](https://img.shields.io/maven-central/v/io.github.af2b/result)](https://central.sonatype.com/artifact/io.github.af2b/result)
[![Javadoc](https://javadoc.io/badge2/io.github.af2b/result/javadoc.svg)](https://javadoc.io/doc/io.github.af2b/result)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/AF2B/Result/badge)](https://scorecard.dev/viewer/?uri=github.com/AF2B/Result)

`Result<T, E>` for Java 21: success or error as a value, matched exhaustively. The core has no runtime dependencies.

## Installation

Maven:

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result</artifactId>
  <version>6</version>
</dependency>
```

Gradle:

```kotlin
implementation("io.github.af2b:result:6")
```

Every artifact has the same version and the group `io.github.af2b`:

| Artifact | What it adds | Java module | Since |
|---|---|---|---|
| `result` | `Result` and its helpers, without dependencies | `io.github.af2b.result` | 1 |
| `result-jackson` | JSON with Jackson 2 | `io.github.af2b.result.jackson` | 3 |
| `result-jackson3` | JSON with Jackson 3 | `io.github.af2b.result.jackson3` | 3 |
| `result-assertj` | AssertJ assertions, for the test scope | `io.github.af2b.result.assertj` | 3 |
| `result-jqwik` | jqwik arbitraries, for property tests | `io.github.af2b.result.jqwik` | 4 |
| `result-spring` | Spring MVC responses, errors as RFC 9457 problem details | `io.github.af2b.result.spring` | 4 |
| `result-webflux` | Spring WebFlux responses, the same as Spring MVC | `io.github.af2b.result.webflux` | 6 |
| `result-spring-boot` | Spring Boot auto-configuration of the Spring MVC or WebFlux module, and springdoc schemas | `io.github.af2b.result.spring.boot` | 6 |
| `result-jaxrs` | Jakarta REST responses, for Jersey, RESTEasy or Quarkus | `io.github.af2b.result.jaxrs` | 6 |
| `result-kotlin` | Kotlin extensions: nullable reads, `kotlin.Result`, a `binding` block and coroutines | `io.github.af2b.result.kotlin` | 6 |
| `result-spring-tx` | Spring transactions rolled back when a method returns an error | `io.github.af2b.result.spring.tx` | 7 |
| `result-resilience4j` | Resilience4j retries and circuit breakers driven by errors | `io.github.af2b.result.resilience4j` | 7 |
| `result-grpc` | gRPC calls answered from a result, failed calls read as one | `io.github.af2b.result.grpc` | 7 |
| `result-graphql` | GraphQL Java fields answered from a result, for Spring for GraphQL too | `io.github.af2b.result.graphql` | 7 |
| `result-micrometer` | Micrometer counters of successes and errors by error type | `io.github.af2b.result.micrometer` | 7 |
| `result-errorprone` | Error Prone checks that catch misuses at compile time | `io.github.af2b.result.errorprone` (automatic) | 7 |
| `result-validation` | Jakarta Validation violations as a result | `io.github.af2b.result.validation` | 4 |
| `result-vavr` | conversions to and from the `Either`, `Try` and `Validation` of Vavr | `io.github.af2b.result.vavr` | 4 |

With Java modules, add `requires io.github.af2b.result;` to `module-info.java`, or the module of the artifact you use. Each extra module requires the core and its library transitively.

## Usage

```java
sealed interface AgeError {}
record NotANumber(String text) implements AgeError {}
record Negative(int value) implements AgeError {}

static Result<Integer, AgeError> parseAge(String text) {
  return Result.attempt(NumberFormatException.class, () -> Integer.parseInt(text))
      .mapErrorTo(AgeError.class, thrown -> new NotANumber(text))
      .filter(age -> age >= 0, Negative::new);
}

static String describe(Result<Integer, AgeError> result) {
  return switch (result) {
    case Result.Ok<Integer, AgeError>(var age) -> "age " + age;
    case Result.Err<Integer, AgeError>(var error) ->
        switch (error) {
          case NotANumber(var text) -> "not a number: " + text;
          case Negative(var value) -> "negative: " + value;
        };
  };
}
```

No `switch` has a `default`. A new case in `AgeError` breaks the build until it is handled.

To validate many items and keep every error:

```java
static Result<List<Integer>, NonEmptyList<AgeError>> parseAges(List<String> lines) {
  return Result.traverseAll(lines, line -> parseAge(line));
}
```

To combine independent fields and keep every error, in argument order:

```java
record Ages(int first, int second, int third) {}

static Result<Ages, NonEmptyList<AgeError>> parseThree(String a, String b, String c) {
  return Result.zipAll(parseAge(a), parseAge(b), parseAge(c), Ages::new);
}
```

## Recipes

The guides in [`docs/`](docs/README.md) show how the parts work together: designing errors, asynchronous steps and moving from exceptions.


Keep the valid lines and drop the others:

```java
static List<Integer> validAges(List<String> lines) {
  return lines.stream().map(line -> parseAge(line)).flatMap(Result::stream).toList();
}
```

Merge the errors kept by `zipAll` into one:

```java
static Result<Ages, String> parseThreeAsText(String a, String b, String c) {
  return parseThree(a, b, c)
      .mapError(errors -> errors.map(Object::toString).reduce((left, right) -> left + "; " + right));
}
```

Validate a form and report every invalid field:

```java
sealed interface FormError {}
record InvalidEmail(String value) implements FormError {}
record InvalidAge(String value) implements FormError {}
record SignUp(String email, int age) {}

static Result<SignUp, NonEmptyList<FormError>> signUp(String email, String age) {
  Result<String, FormError> checkedEmail =
      Result.<String, FormError>ok(email).filter(text -> text.contains("@"), InvalidEmail::new);
  Result<Integer, FormError> checkedAge =
      parseAge(age).mapErrorTo(FormError.class, error -> new InvalidAge(age));
  return Result.zipAll(checkedEmail, checkedAge, SignUp::new);
}
```

Combine up to eight results and stop at the first error:

```java
static Result<Ages, AgeError> parseThreeOrFirstError(String a, String b, String c) {
  return Result.zip(parseAge(a), parseAge(b), parseAge(c), Ages::new);
}
```

Chain asynchronous steps that each give a result; the first error skips the next steps:

```java
static CompletionStage<Result<String, AgeError>> describeLater(
    CompletionStage<Result<Integer, AgeError>> age) {
  return ResultStages.map(age, value -> "age " + value);
}
```

Turn asynchronous code into a result, with the rules of `attempt`:

```java
static CompletionStage<Result<String, IOException>> download(CompletionStage<String> request) {
  return Result.fromStage(IOException.class, request);
}
```

Run every step concurrently and wait for all, keeping the order of the items:

```java
static CompletionStage<Result<List<Integer>, AgeError>> parseAllAsync(
    List<String> lines, Executor executor) {
  return Result.traverseAsync(
      lines, line -> CompletableFuture.supplyAsync(() -> parseAge(line), executor));
}
```

Start from a value that may be `null`, and act on the outcome at the end of the chain:

```java
static void printAge(Map<String, String> settings) {
  Result.ofNullable(settings.get("age"), () -> "no age")
      .flatMap(text -> parseAge(text).mapError(Object::toString))
      .ifOkOrElse(age -> System.out.println("age " + age), System.err::println);
}
```

Say where an error happened, without an exception and its stack trace:

```java
static Result<Integer, ErrorContext<AgeError>> readAge(Map<String, String> form) {
  return parseAge(form.getOrDefault("age", ""))
      .context("reading the age")
      .mapError(error -> error.within("signing up"));
}
```

`describe()` gives `signing up: reading the age: NotANumber[text=]`, and `error()` keeps the error to match on.

Stop at the first error of steps that run concurrently, and cancel the others:

```java
static CompletionStage<Result<List<Integer>, AgeError>> parseAllOrFirstError(
    List<String> lines, Executor executor) {
  return ResultStages.traverseFailFast(
      lines, line -> CompletableFuture.supplyAsync(() -> parseAge(line), executor));
}
```

Cancelling a stage frees what waits on it; it does not interrupt the code that computes it.

Hold at least one element, with `NonEmptySet` and `NonEmptyMap` next to `NonEmptyList`:

```java
static Optional<NonEmptySet<String>> plans(List<String> lines) {
  return NonEmptySet.from(lines);
}
```

Work next to code that throws, and throw again at the edge:

```java
static String readName(Path file) throws IOException {
  return Result.attempt(IOException.class, () -> Files.readString(file))
      .map(String::strip)
      .filter(name -> !name.isEmpty(), name -> new IOException("empty file: " + file))
      .orElseThrow(error -> error);
}
```

## JSON

Add `result-jackson` for Jackson 2 and register its `ResultModule`. A success is written as `{"ok": value}` and a failure as `{"err": error}`:

```java
static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new ResultModule());

static Result<Integer, String> fromJson(String json) throws JsonProcessingException {
  return MAPPER.readValue(json, new TypeReference<Result<Integer, String>>() {});
}
```

Reading needs the full type, as in the `TypeReference` above. JSON of any other shape, holding `null`, or a JSON `null` or missing field where a result is expected, is rejected.

For Jackson 3, add `result-jackson3` instead. Its `ResultModule` writes and reads the same JSON:

```java
static final JsonMapper JSON_MAPPER =
    JsonMapper.builder().addModule(new io.github.af2b.result.jackson3.ResultModule()).build();

static String toJson(Result<Integer, String> result) {
  return JSON_MAPPER.writeValueAsString(result);
}
```

Both modules also read a `NonEmptySet` from a JSON array and write and read a `NonEmptyMap` as a JSON object, in their order; an empty array or object, or one holding `null`, is rejected. A `NonEmptyList` keeps the shape of its record, `{"head": first, "tail": [rest]}`.

Both modules run in a GraalVM native image without reflection configuration; `make native` checks it.

## Spring MVC

Add `result-spring` and declare a `ResultResponseAdvice` bean. Controllers then return a `Result`: a success answers with the value as the body and the status of the `@ResponseStatus` of the method, `200 OK` without one, `Unit` answers `204 No Content`, and an error answers with the RFC 9457 problem detail its mapper builds, as `application/problem+json`:

```java
@Bean
static ResultResponseAdvice resultResponseAdvice() {
  return new ResultResponseAdvice(
      error ->
          switch (error) {
            case NotANumber(var text) ->
                ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Not a number: " + text);
            case Negative(var value) ->
                ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Negative: " + value);
            default -> ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
          });
}

@RestController
static final class AgeController {
  @GetMapping("/ages/{text}")
  Result<Integer, AgeError> age(@PathVariable("text") String text) {
    return parseAge(text);
  }
}
```

A controller may also return a `CompletableFuture` of a `Result`: the answer is the same once it completes. With Spring Boot, `result-spring-boot` declares the bean (see [Spring Boot](#spring-boot)). The tests run the module inside a Spring Boot 4 application and call it over HTTP.

The advice answers a result as the entity it stands for, before Spring picks a converter: the value is negotiated as if the method had returned it, so a `Result<String, E>` of a method that produces `text/plain` answers plain text, and a problem is negotiated as Spring does for the `ProblemDetail` of an exception, so a browser that accepts only HTML still reads it as `application/problem+json`. This needs the advice to be a bean of the application context; outside one, as in a standalone `MockMvc`, it rewrites the body once Spring has picked a converter for the result.

Without a mapper, errors that are Spring `ErrorResponse`s keep their own problem detail and any other error answers a bare `500`, so nothing internal reaches the client. Where a `ResponseEntity` is needed, such as for `201 Created`, `ResultResponses.toResponse` builds the same responses.

`ProblemMapper.responseStatuses()` also reads `@ResponseStatus` on the class of an error, or on an interface it implements, so that error types carry their own status:

```java
@ResponseStatus(code = HttpStatus.NOT_FOUND, reason = "No such order")
record MissingOrder(String id) {}
```

## Spring WebFlux

`result-webflux` does the same for WebFlux. Register a `ResultResponseHandler`, and controllers return a `Result` or a `Mono` of a `Result`. It has the same `ProblemMapper` and `ResultResponses` as `result-spring`, in its own package.

## Spring Boot

With `result-spring-boot` next to `result-spring` or `result-webflux`, Spring Boot 4 configures the module by itself: no bean to declare. It reads a `ProblemMapper<Object>` bean when there is one, and otherwise uses `ProblemMapper.responseStatuses()`. A `ResultResponseAdvice` or `ResultResponseHandler` bean of the application replaces its own. The test slices `@WebMvcTest` and `@WebFluxTest` apply the same configuration, so a controller answers there as it does in the application.

With `result-jackson3` as well, it declares its `ResultModule` as a bean, which Spring Boot adds to the JSON mapper of the application: a result inside a body, such as a field of a record, is written and read as `{"ok": value}` or `{"err": error}`. A `ResultModule` bean of the application replaces it. The test slice `@JsonTest` has it too.

With springdoc, the OpenAPI document describes the value of a success, not the `Result`: an endpoint that returns `Result<Order, OrderError>` answers an `Order`, and one that returns `Result<Unit, OrderError>` answers `204 No Content` with no body.

## Jakarta REST

`result-jaxrs` lets resource methods return a `Result` on any Jakarta REST 4 server, such as Jersey, RESTEasy or Quarkus. Register `ResultResponseFilter` as a provider. A success keeps the status and media type of the method, `Unit` answers `204 No Content`, and an error answers the `Response` of an `ErrorMapper`:

```java
static Response ageError(AgeError error) {
  return switch (error) {
    case NotANumber(var text) -> Problem.response(Response.Status.BAD_REQUEST, "Not a number: " + text);
    case Negative(var value) -> Problem.response(Response.Status.BAD_REQUEST, "Negative: " + value);
  };
}
```

`Problem` is an RFC 9457 problem detail, written as `application/problem+json` by the JSON provider of the server. Without a mapper, a `WebApplicationException` answers its own response and any other error a bare `500`.

## Kotlin

`result-kotlin` adds extensions for Kotlin 2.3 and newer:

```kotlin
val order: Result<Order, OrderError> = binding {
  val customer = findCustomer(id).bind()
  val items = findItems(customer).bind()
  Order(customer, items)
}

val email: String? = findEmail(id).getOrNull()
val parsed: Result<Int, String> = text.toIntOrNull().toResult { "not a number: $text" }
```

`bind` reads the value of a result or leaves the `binding` block with its error. `toKotlinResult` and `toResult` convert to and from `kotlin.Result`, and `combine` turns a list of results into one.

With coroutines, `suspendBinding` lets the block call suspending functions, and `combine` on a `Flow` of results collects the values and stops the flow at the first error. The `Flow` extension needs `kotlinx-coroutines-core`, which the module does not bring.

```kotlin
suspend fun order(id: OrderId): Result<Order, OrderError> = suspendBinding {
  val customer = fetchCustomer(id).bind()
  Order(customer, fetchItems(customer).bind())
}
```

## Jakarta Validation

Add `result-validation` to get the violations of a bean as a result, sorted by property path so the same bean always gives the same list:

```java
record Account(@NotBlank String name, @Min(0) int age) {}

static Result<Account, NonEmptyList<String>> checkAccount(Validator validator, Account account) {
  return BeanValidation.validate(validator, account)
      .mapError(
          violations ->
              violations.map(violation -> violation.getPropertyPath() + " " + violation.getMessage()));
}
```

## Vavr

Add `result-vavr` to call code written with Vavr, or to move away from it one module at a time:

```java
static Either<AgeError, Integer> parseAgeForVavr(String text) {
  return VavrResults.toEither(parseAge(text));
}

static Result<Integer, Throwable> fromVavr(Try<Integer> attempt) {
  return VavrResults.fromTry(attempt);
}
```

## Transactions

Spring rolls a transaction back when a method throws, not when it returns an error. Add `result-spring-tx` and declare its advisor as an infrastructure bean, which `@EnableTransactionManagement` applies; a `@Transactional` method that returns an error then rolls back too:

```java
@Bean
@Role(BeanDefinition.ROLE_INFRASTRUCTURE)
static ResultRollbackAdvisor resultRollbackAdvisor(TransactionAttributeSource attributes) {
  return new ResultRollbackAdvisor(attributes);
}
```

With `result-spring-boot`, the advisor is configured by itself. Without annotations, `ResultTransactions.execute(transactions, () -> step())` runs a step in a transaction that an error rolls back.

## Resilience4j

`result-resilience4j` retries a step and opens a circuit breaker on the errors it returns, as on the exceptions it throws:

```java
static RetryConfig retryNotANumber() {
  return ResultRetries.<Integer, AgeError>retryingErrors(
      RetryConfig.custom().maxAttempts(3).build(), error -> error instanceof NotANumber);
}
```

`ResultCircuitBreakers.recordingErrors` does the same for a `CircuitBreakerConfig`. Each needs its own Resilience4j artifact, which the module does not bring.

## gRPC

`result-grpc` answers a unary call from a result, and reads a failed call as a `Status`:

```java
static void answerAge(String text, StreamObserver<Integer> answer) {
  GrpcResults.complete(answer, parseAge(text), error -> Status.INVALID_ARGUMENT);
}
```

An error never maps to `OK`: the call would succeed without a value.

## GraphQL

`result-graphql` answers a field of GraphQL Java from a result. An error leaves the field `null` and adds an entry to the `errors` of the response, at the path of the field. Spring for GraphQL accepts the same return value from a controller:

```java
static DataFetcherResult<Integer> ageField(DataFetchingEnvironment environment) {
  return GraphQLResults.toFetcherResult(
      environment, parseAge(environment.getArgument("age")), error -> "invalid age");
}
```

The message reaches the client: keep internal and personal details out of it.

## Micrometer

`result-micrometer` counts the outcomes of a step, tagged `outcome` and `error`:

```java
static Result<Integer, AgeError> countedAge(MeterRegistry registry, String text) {
  return ResultMeter.<AgeError>of(registry, "age.parse").record(parseAge(text));
}
```

The error tag is the name of an enum constant or the simple name of the error class, such as `NotANumber`. Every value becomes a time series: name errors from a small, fixed set.

## Error Prone

`result-errorprone` adds checks to the compiler with [Error Prone](https://errorprone.info):

| Check | Severity | Finds |
|---|---|---|
| `ResultOfVoid` | error | `Result<Void, E>`, which can never succeed; use `Unit` |
| `NestedResult` | warning | `map` with a function that returns a result; use `flatMap` |
| `ResultSwitchDefault` | warning | a `default` branch, or a pattern such as `case Result<?, ?> any` without a guard, in a `switch` over a result, which hides a missing case |

Add it to the annotation processor path, next to Error Prone:

```xml
<path>
  <groupId>io.github.af2b</groupId>
  <artifactId>result-errorprone</artifactId>
  <version>7</version>
</path>
```

## Tests

Add `result-assertj` in the test scope and import `ResultAssert.assertThat` statically, next to the `assertThat` of AssertJ:

```java
static void checkParseAge() {
  assertThat(parseAge("42")).isOk().hasValue(42);
  assertThat(parseAge("-1")).hasError(new Negative(-1));
  assertThat(parseAge("x")).hasErrorSatisfying(error -> assertThat(error).isInstanceOf(NotANumber.class));
  assertThat(parseAge("x")).extractingError().isInstanceOf(NotANumber.class);
}
```

A failed check prints the whole result, so it shows the error that was not expected.

Add `result-jqwik` in the test scope, and jqwik generates `@ForAll` parameters of type `Result`, `NonEmptyList`, `NonEmptySet` and `NonEmptyMap` from the arbitraries of their type arguments. `ResultArbitraries` builds them explicitly, for `@Provide` methods:

```java
@Property
void swappingTwiceChangesNothing(@ForAll Result<Integer, String> result) {
  assertThat(result.swap().swap()).isEqualTo(result);
}
```

Every Java example of this file is compiled by `make check`.

## Operations

| Group | Methods |
|---|---|
| create | `ok`, `err`, `fromOptional`, `ofNullable`, `attempt`, `attemptRun`, `fromStage` |
| JSON | `ResultModule` for Jackson 2 or Jackson 3 |
| transform | `map`, `mapError`, `mapErrorTo`, `mapBoth`, `flatMap`, `flatten`, `filter`, `swap` |
| combine, first error | `zip` (2 to 8 results), `sequence`, `traverse` (lists and streams), `toResultList` |
| combine, every error | `zipAll` (2 to 8 results), `sequenceAll`, `traverseAll`, `partition`, `toPartition` |
| combine, asynchronous | `sequenceAsync`, `sequenceAllAsync`, `traverseAsync` |
| chain, asynchronous | `ResultStages.map`, `mapError`, `flatMap`, `compose`, `recover`, `orElseCompose` |
| observe | `peek`, `peekError` |
| consume | `fold`, `getOrElse`, `orElseThrow`, `toOptional`, `errorOptional`, `stream`, `isOk`, `isErr`, `ifOk`, `ifErr`, `ifOkOrElse` |
| recover | `recover`, `orElse` |
| `NonEmptyList` | `of`, `from`, `toNonEmptyList`, `map`, `flatMap`, `filter`, `append`, `concat`, `reduce`, `last`, `stream`, `sorted`, `distinct`, `zip`, `groupBy` |

- Values and errors are never `null`. Use `Unit` for a success without a value.
- `toOptional` and `stream` discard the error; `errorOptional` discards the value.
- Results, `NonEmptyList` and `Partition` are serializable when what they hold is.
- The asynchronous methods wait for every stage, in the order given; an error does not cancel the other stages.
- `NonEmptyList.reduce` merges the errors kept by `zipAll` and `traverseAll` into one, with no seed.
- The Javadoc of each type and method says with `@since` the version that added it. Its examples are regions of the tests, so they compile and pass with every build.
- `attempt` captures only the expected exception. Anything else propagates.
- `toResultList` consumes the whole stream before giving the first error. `sequence` and `traverse` on a stream stop at it.
- `fromStage` applies the rules of `attempt` to a `CompletionStage`.
- The package is annotated with `@CheckReturnValue`: Error Prone reports a result that is ignored.
- On JDK 22 and newer, NullAway also checks nullness inside generic types when they are assigned or returned, such as `List<@Nullable String>` where `List<String>` is expected. It does not yet catch every case reached through type inference.

## Performance

`ComparisonBenchmark` writes one rule four ways and rejects an input that breaks it, as most expected failures do. On an Intel Core i5-12400F with JDK 25, `make bench BENCH_ARGS="ComparisonBenchmark -wi 3 -i 5"` gave:

| Way | Accepted, ns | Rejected, ns | Rejected, bytes allocated |
|---|---|---|---|
| `Result` | 2.3 | 3.8 | 32 |
| Vavr `Either` | 2.0 | 3.8 | 32 |
| exception | 0.4 | 492 | 728 |
| `Optional` | 2.0 | 0.8 | 0, and the reason is lost |

A result costs what an `Either` costs. Rejecting with an exception costs about 130 times more, most of it to fill the stack trace. The numbers vary with the machine; run the benchmark on yours before relying on them.

Time varies with the machine; the bytes an operation allocates do not. CI runs `make bench-alloc` on JDK 25 and fails when an operation of `ResultBenchmark` allocates more than its baseline.

## Versions and compatibility

Versions are whole numbers: v1, v2, v3. Every artifact of a release has the same number, and the Maven version is that number without the `v`, such as `4`.

A new version keeps code written against the version before it working: it still compiles, and jars built against the older version still link. Every build checks this with japicmp, which compares each artifact with the last release and fails on any source or binary incompatibility. Review catches the breaks a tool cannot see.

A break is any of these:

- removing or renaming a public type, method or field of an exported package, or changing its signature;
- changing documented behaviour, such as the exception a method throws or the JSON a module writes and reads;
- changing the serialized form of a serializable type;
- raising the minimum Java version, now 21, or the major version of a library that a module needs, such as Jackson, Spring or Vavr.

Each module supports these versions of its libraries and newer ones in the same major version. `make compat` runs the tests against the oldest of them, in CI too:

| Library | Oldest supported |
|---|---|
| Jackson 2 | 2.20.0 |
| Jackson 3 | 3.0.0 |
| Spring Framework | 7.0.0 |
| Spring Boot | 4.0.0 |
| springdoc-openapi | 3.0.0 |
| Jakarta Validation, Hibernate Validator | 3.1.0, 9.0.0 |
| Vavr | 1.0.0 |
| Jakarta REST (tested with Jersey) | 4.0.0 |
| Kotlin | 2.3 |
| jqwik | 1.9.0 |
| AssertJ | 3.25.0 |
| kotlinx-coroutines | 1.8.0 |
| Resilience4j | 2.0.0 |
| gRPC | 1.60.0 |
| GraphQL Java | 22.0 |
| Micrometer | 1.13.0 |

The policy does not cover packages that a module does not export, the text of `toString` and of exception messages, or the tests and benchmarks.

A break ships this way:

1. The API that goes away is first marked `@Deprecated(forRemoval = true)`, with its replacement in the Javadoc, in at least one released version.
2. The break lands in a later version whose notes in `CHANGELOG.md` have a `### Breaking` section that lists every break and how to migrate.
3. The only exception is a security fix that cannot be made otherwise. Its notes say so.

Only the latest version receives fixes, security fixes included, and fixes are not backported (see [SECURITY.md](SECURITY.md)). A version without a `### Breaking` section replaces the one before it without changes, so upgrading is how to get a fix.

## Development

Requirements: JDK 21 or newer and `make`. The Maven Wrapper downloads the pinned Maven.

| Command | What it does |
|---|---|
| `make build` | compiles; any warning fails |
| `make test` | runs the tests, property tests included |
| `make mutation` | runs mutation testing; a surviving mutant fails |
| `make compat` | runs the tests against the oldest supported version of each library |
| `make bench` | runs the JMH benchmarks with the allocation profiler; `BENCH_ARGS=ComparisonBenchmark` runs only the comparison below |
| `make bench-alloc` | fails when an operation allocates more bytes than `benchmarks/allocation-baseline.json`, taken with JDK 25 |
| `make bench-baseline` | rewrites the allocation baseline from a run on this JDK, when a rise is meant |
| `make fuzz-build` | builds the Jazzer fuzz targets of `fuzz/` and runs them on their seeds; ClusterFuzzLite fuzzes them in CI |
| `make examples` | builds the example application of `examples/` and runs its tests |
| `make format` | formats the code with google-java-format, and the Kotlin code with ktfmt |
| `make lint` | fails on unformatted code |
| `make docs` | builds the Javadoc; any warning fails |
| `make check` | compiles with Error Prone and NullAway, tests, builds the jars Maven Central receives, compiles the README examples and uses the jars as a consumer |
| `make reproducible` | builds every jar twice and fails unless both builds are identical |
| `make native` | runs the JSON, Resilience4j, gRPC and Micrometer modules in a GraalVM native image; needs `native-image` |
| `make install` | installs every module in the local Maven repository |
| `make release TAG=v1` | uploads to Maven Central |
| `make github-release TAG=v1` | publishes the GitHub release with the notes of `CHANGELOG.md` |
| `make clean` | removes build output |

## Publishing

Every release attaches the signed jars, poms and CycloneDX SBOMs of every module to its GitHub release, and the jars carry a [build provenance attestation](https://github.com/AF2B/Result/attestations), which `gh attestation verify result-N.jar --repo AF2B/Result` checks. The build is reproducible: the same sources give the same jars, byte for byte. Releases go to [Maven Central](https://central.sonatype.com/artifact/io.github.af2b/result) under the `io.github.af2b` namespace. The `release` workflow signs them with a GPG key and reads the repository secrets `CENTRAL_USERNAME`, `CENTRAL_PASSWORD` (a portal token), `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE`.

Versions are whole numbers, as described in [Versions and compatibility](#versions-and-compatibility).

Then, for each release:

1. Set a version without `-SNAPSHOT` in every `pom.xml`, move the `[Unreleased]` notes of `CHANGELOG.md` under `## [N] - date`, and merge into `main`. The GitHub release takes its notes from that section.
2. Wait until CI passes on `main` for the merged commit, then push the tag `vN`. The `release` workflow checks that every CI job passed on that commit, waiting while it runs, and publishes nothing otherwise. It then uploads the artifact and publishes the GitHub release.
3. Confirm the publication in the portal. A published version cannot be changed or removed.
4. Merge the pull request the workflow opens to move to the next `-SNAPSHOT` version and compare the API with the release. Close and reopen it first, so CI runs.

`make check` fails when a change breaks code written against the last release. To break the API on purpose, set `api.breakOnChange` to `false` in `pom.xml` and explain the break in `CHANGELOG.md`; the next-version pull request turns the check back on.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Report vulnerabilities as described in [SECURITY.md](SECURITY.md).

## License

MIT. See [LICENSE](LICENSE).
