# Operations

Every operation by what it does. The [Javadoc](https://javadoc.io/doc/io.github.af2b/result) has the details of each one, with an example that runs in the tests.

| Group | Methods |
|---|---|
| create | `ok`, `err`, `fromOptional`, `ofNullable`, `attempt`, `attemptRun`, `fromStage` |
| JSON | `ResultModule` for Jackson 2 or Jackson 3 |
| transform | `map`, `mapError`, `mapErrorTo`, `mapBoth`, `flatMap`, `flatten`, `filter`, `swap` |
| combine, first error | `zip` (2 to 8 results), `sequence`, `traverse` (lists and streams), `toResultList` |
| combine, every error | `zipAll` (2 to 8 results), `sequenceAll`, `traverseAll` (lists and streams), `partition`, `toPartition` |
| combine, asynchronous | `sequenceAsync`, `sequenceAllAsync`, `traverseAsync`, `traverseAllAsync` |
| chain, asynchronous | `ResultStages.map`, `mapError`, `flatMap`, `compose`, `recover`, `orElse`, `orElseCompose`, `context` |
| observe | `peek`, `peekError` |
| consume | `fold`, `getOrElse`, `orElseThrow`, `toOptional`, `errorOptional`, `stream`, `isOk`, `isErr`, `ifOk`, `ifErr`, `ifOkOrElse` |
| recover | `recover`, `orElse` |
| combine, asynchronous, fail fast | `ResultStages.sequenceFailFast`, `traverseFailFast` |
| add context | `context`, `ErrorContext.of`, `within`, `describe`, `trail` |
| `NonEmptyList` | `of`, `from`, `toNonEmptyList`, `map`, `flatMap`, `filter`, `append`, `prepend`, `concat`, `reduce`, `last`, `size`, `stream`, `toList`, `toNonEmptySet`, `sorted`, `distinct`, `zip`, `groupBy` |
| `NonEmptySet` | `of`, `from`, `toNonEmptySet`, `add`, `union`, `contains`, `first`, `map`, `filter`, `size`, `stream`, `toSet`, `toNonEmptyList` |
| `NonEmptyMap` | `of`, `from`, `put`, `get`, `containsKey`, `keys`, `values`, `mapValues`, `filter`, `size`, `stream`, `toMap` |

## Rules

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
