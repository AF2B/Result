# Result

`Result<T, E>` for Java 21: success or error as a value, matched exhaustively. No runtime dependencies.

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

```text
Result<List<Integer>, NonEmptyList<AgeError>> ages =
    Result.traverseAll(lines, line -> parseAge(line));
```

## Operations

| Group | Methods |
|---|---|
| create | `ok`, `err`, `fromOptional`, `attempt`, `attemptRun` |
| transform | `map`, `mapError`, `mapErrorTo`, `flatMap`, `filter` |
| combine, first error | `zip`, `sequence`, `traverse`, `toResultList` |
| combine, every error | `zipAll`, `sequenceAll`, `traverseAll`, `partition`, `toPartition` |
| observe | `peek`, `peekError` |
| consume | `fold`, `getOrElse`, `toOptional` |
| recover | `recover`, `orElse` |

- Values and errors are never `null`. Use `Unit` for a success without a value.
- `toOptional` discards the error.
- `attempt` captures only the expected exception. Anything else propagates.
- `toResultList` consumes the whole stream before giving the first error.

## Development

Requirements: JDK 21 or newer and `make`. The Maven Wrapper downloads the pinned Maven.

| Command | What it does |
|---|---|
| `make build` | compiles; any warning fails |
| `make test` | runs the tests |
| `make format` | formats the code with google-java-format |
| `make lint` | fails on unformatted code |
| `make docs` | builds the Javadoc; any warning fails |
| `make check` | everything the CI checks, including the jars Maven Central receives |
| `make install` | installs in the local Maven repository |
| `make release TAG=v0.1.0` | uploads to Maven Central |
| `make clean` | removes build output |

## Publishing

Not published yet. Before the first release:

1. Create an account in the [Central Portal](https://central.sonatype.com) and verify the `io.github.af2b` namespace.
2. Create a GPG key and send the public part to a key server.
3. Add the repository secrets `CENTRAL_USERNAME`, `CENTRAL_PASSWORD` (a portal token), `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE`.
4. Make the repository public, since the artifact points to it.

Then, for each release:

1. Set a version without `-SNAPSHOT` in `pom.xml`, update `CHANGELOG.md` and merge into `main`.
2. Push the tag `vX.Y.Z`. The `release` workflow uploads the artifact.
3. Confirm the publication in the portal. A published version cannot be changed or removed.

## License

MIT. See [LICENSE](LICENSE).
