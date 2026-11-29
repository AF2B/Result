# Result

[![Maven Central](https://img.shields.io/maven-central/v/io.github.af2b/result)](https://central.sonatype.com/artifact/io.github.af2b/result)
[![Javadoc](https://javadoc.io/badge2/io.github.af2b/result/javadoc.svg)](https://javadoc.io/doc/io.github.af2b/result)

`Result<T, E>` for Java 21: success or error as a value, matched exhaustively. No runtime dependencies.

## Installation

Maven:

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result</artifactId>
  <version>1</version>
</dependency>
```

Gradle:

```kotlin
implementation("io.github.af2b:result:1")
```

With Java modules, add `requires io.github.af2b.result;` to `module-info.java`.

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

Turn asynchronous code into a result, with the rules of `attempt`:

```java
static CompletionStage<Result<String, IOException>> download(CompletionStage<String> request) {
  return Result.fromStage(IOException.class, request);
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

With Jackson 2 on the class path, register `ResultModule`. A success is written as `{"ok": value}` and a failure as `{"err": error}`:

```java
static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new ResultModule());

static Result<Integer, String> fromJson(String json) throws JsonProcessingException {
  return MAPPER.readValue(json, new TypeReference<Result<Integer, String>>() {});
}
```

Reading needs the full type, as in the `TypeReference` above. JSON of any other shape, or holding `null`, is rejected. Jackson stays optional: the rest of the library does not need it.

Every Java example of this file is compiled by `make check`.

## Operations

| Group | Methods |
|---|---|
| create | `ok`, `err`, `fromOptional`, `attempt`, `attemptRun`, `fromStage` |
| JSON | `ResultModule` for Jackson 2 |
| transform | `map`, `mapError`, `mapErrorTo`, `flatMap`, `filter` |
| combine, first error | `zip`, `sequence`, `traverse` (lists and streams), `toResultList` |
| combine, every error | `zipAll` (2 to 5 results), `sequenceAll`, `traverseAll`, `partition`, `toPartition` |
| observe | `peek`, `peekError` |
| consume | `fold`, `getOrElse`, `orElseThrow`, `toOptional` |
| recover | `recover`, `orElse` |

- Values and errors are never `null`. Use `Unit` for a success without a value.
- `toOptional` discards the error.
- `attempt` captures only the expected exception. Anything else propagates.
- `toResultList` consumes the whole stream before giving the first error. `sequence` and `traverse` on a stream stop at it.
- `fromStage` applies the rules of `attempt` to a `CompletionStage`.
- The package is annotated with `@CheckReturnValue`: Error Prone reports a result that is ignored.
- On JDK 22 and newer, NullAway also checks nullness inside generic types when they are assigned or returned, such as `List<@Nullable String>` where `List<String>` is expected. It does not yet catch every case reached through type inference.

## Development

Requirements: JDK 21 or newer and `make`. The Maven Wrapper downloads the pinned Maven.

| Command | What it does |
|---|---|
| `make build` | compiles; any warning fails |
| `make test` | runs the tests, property tests included |
| `make mutation` | runs mutation testing; a surviving mutant fails |
| `make bench` | runs the JMH benchmarks with the allocation profiler |
| `make format` | formats the code with google-java-format |
| `make lint` | fails on unformatted code |
| `make docs` | builds the Javadoc; any warning fails |
| `make check` | compiles with Error Prone and NullAway, tests, builds the jars Maven Central receives, compiles the README examples and uses the jar as a consumer |
| `make install` | installs in the local Maven repository |
| `make release TAG=v1` | uploads to Maven Central |
| `make github-release TAG=v1` | publishes the GitHub release with the notes of `CHANGELOG.md` |
| `make clean` | removes build output |

## Publishing

Every release attaches the signed jars, the pom and a CycloneDX SBOM to its GitHub release, and the jars carry a [build provenance attestation](https://github.com/AF2B/Result/attestations), which `gh attestation verify result-N.jar --repo AF2B/Result` checks. Releases go to [Maven Central](https://central.sonatype.com/artifact/io.github.af2b/result) under the `io.github.af2b` namespace. The `release` workflow signs them with a GPG key and reads the repository secrets `CENTRAL_USERNAME`, `CENTRAL_PASSWORD` (a portal token), `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE`.

Versions are whole numbers: v1, v2, v3. The Maven version is the same number without the `v`, such as `1`. Any new version may change the API, so `CHANGELOG.md` says what changed.

Then, for each release:

1. Set a version without `-SNAPSHOT` in `pom.xml`, move the `[Unreleased]` notes of `CHANGELOG.md` under `## [N] - date`, and merge into `main`. The GitHub release takes its notes from that section.
2. Push the tag `vN`. The `release` workflow uploads the artifact and publishes the GitHub release.
3. Confirm the publication in the portal. A published version cannot be changed or removed.
4. Merge the pull request the workflow opens to move to the next `-SNAPSHOT` version and compare the API with the release. Close and reopen it first, so CI runs.

`make check` fails when a change breaks code written against the last release. To break the API on purpose, set `api.breakOnChange` to `false` in `pom.xml` and explain the break in `CHANGELOG.md`; the next-version pull request turns the check back on.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Report vulnerabilities as described in [SECURITY.md](SECURITY.md).

## License

MIT. See [LICENSE](LICENSE).
