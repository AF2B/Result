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

To validate the fields of a record and keep every error, in field order:

```text
Result<Person, NonEmptyList<FieldError>> person =
    Result.zipAll(name(input), email(input), parseAge(input.age()), Person::new);
```

## Operations

| Group | Methods |
|---|---|
| create | `ok`, `err`, `fromOptional`, `attempt`, `attemptRun`, `fromStage` |
| transform | `map`, `mapError`, `mapErrorTo`, `flatMap`, `filter` |
| combine, first error | `zip`, `sequence`, `traverse`, `toResultList` |
| combine, every error | `zipAll` (2 to 5 results), `sequenceAll`, `traverseAll`, `partition`, `toPartition` |
| observe | `peek`, `peekError` |
| consume | `fold`, `getOrElse`, `orElseThrow`, `toOptional` |
| recover | `recover`, `orElse` |

- Values and errors are never `null`. Use `Unit` for a success without a value.
- `toOptional` discards the error.
- `attempt` captures only the expected exception. Anything else propagates.
- `toResultList` consumes the whole stream before giving the first error.
- `fromStage` applies the rules of `attempt` to a `CompletionStage`.
- The package is annotated with `@CheckReturnValue`: Error Prone reports a result that is ignored.

## Development

Requirements: JDK 21 or newer and `make`. The Maven Wrapper downloads the pinned Maven.

| Command | What it does |
|---|---|
| `make build` | compiles; any warning fails |
| `make test` | runs the tests, property tests included |
| `make mutation` | runs mutation testing; a surviving mutant fails |
| `make format` | formats the code with google-java-format |
| `make lint` | fails on unformatted code |
| `make docs` | builds the Javadoc; any warning fails |
| `make check` | compiles with Error Prone and NullAway, tests, and builds the jars Maven Central receives |
| `make install` | installs in the local Maven repository |
| `make release TAG=v0.1.0` | uploads to Maven Central |
| `make github-release TAG=v0.1.0` | publishes the GitHub release with the notes of `CHANGELOG.md` |
| `make clean` | removes build output |

## Publishing

Not published yet. Before the first release:

1. Create an account in the [Central Portal](https://central.sonatype.com) and verify the `io.github.af2b` namespace.
2. Create a GPG key and send the public part to a key server.
3. Add the repository secrets `CENTRAL_USERNAME`, `CENTRAL_PASSWORD` (a portal token), `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE`.
4. Make the repository public, since the artifact points to it.

Then, for each release:

1. Set a version without `-SNAPSHOT` in `pom.xml`, move the `[Unreleased]` notes of `CHANGELOG.md` under `## [X.Y.Z] - date`, and merge into `main`. The GitHub release takes its notes from that section.
2. Push the tag `vX.Y.Z`. The `release` workflow uploads the artifact and publishes the GitHub release.
3. Confirm the publication in the portal. A published version cannot be changed or removed.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). Report vulnerabilities as described in [SECURITY.md](SECURITY.md).

## License

MIT. See [LICENSE](LICENSE).
