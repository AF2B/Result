# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/). Versions are whole numbers: v1, v2, v3. Any new version may change the API, so read its notes before upgrading.

## [Unreleased]

### Added

- Fuzzing of both JSON modules with Jazzer, run by ClusterFuzzLite on every pull request and every week.
- CodeQL analysis of the code and the workflows on every change.
- The build provenance of every release as a `.intoto.jsonl` file of the GitHub release.

### Fixed

- Both JSON modules read a JSON `null`, or a missing result field, as a Java `null`. They now reject it, as a result is never `null`. Found by the fuzzer.

### Changed

- `SECURITY.md` says how to report a vulnerability, how fast it is answered and how it is disclosed.

## [3] - 2026-11-29

### Added

- `result-jackson3`, which reads and writes results as JSON with Jackson 3, in the same shape as the Jackson 2 module.
- `result-assertj`, with AssertJ assertions for results: `isOk`, `isErr`, `hasValue`, `hasError`, `hasValueSatisfying` and `hasErrorSatisfying`.
- `Result.stream`, which keeps the value and drops the error.
- `NonEmptyList.reduce`, which merges the errors kept by `zipAll` and `traverseAll` into one.
- `@since` in the Javadoc of every public type and method.
- Checks that two builds give the same jars and that both JSON modules run in a GraalVM native image.
- OpenSSF Scorecard analysis and badge.

### Changed

- The library is split into modules. `ResultModule` for Jackson 2 moved to the `result-jackson` artifact, in the same package; add that artifact to keep using it. The core `result` artifact has no dependency on Jackson anymore.

## [2] - 2026-11-29

### Added

- `ResultModule`, which reads and writes results as JSON with Jackson 2, an optional dependency.
- API compatibility check against the last release.
- CycloneDX SBOM and build provenance attestation for every release.
- Recipes in the README.

### Changed

- Tests run on JUnit 6.
- After a release, the workflow opens the pull request that moves to the next version.

## [1] - 2026-11-28

### Added

- `Result<T, E>` as sealed records, with `ok`, `err`, `fromOptional`, `attempt` and `attemptRun`.
- `map`, `mapError`, `mapErrorTo`, `flatMap`, `zip`, `filter`, `peek`, `peekError`, `orElse`, `recover`, `fold`, `getOrElse` and `toOptional`.
- `traverse` and `sequence`, which stop at the first error.
- `traverseAll`, `sequenceAll`, `zipAll` and `partition`, which keep every error.
- Stream collectors `toResultList` and `toPartition`.
- `Unit`, `NonEmptyList` and `Partition`.
- JSpecify nullness annotations.
- `orElseThrow`, to go back to exceptions.
- `zipAll` for three, four and five results, with `Function3`, `Function4` and `Function5`.
- `fromStage`, to settle a `CompletionStage` as a result.
- `NonEmptyList.size`, `map`, `concat` and iteration.
- `@CheckReturnValue` on the package, so Error Prone reports an ignored result.
- `sequence` and `traverse` for streams, which stop reading at the first error.
- JMH benchmarks of time and allocation.

### Changed

- `map`, `mapError`, `mapErrorTo`, `flatMap` and `orElse` reuse the case that passes through instead of allocating a copy.

### Fixed

- `attempt` fails when the action returns `null`, instead of capturing the `NullPointerException` as an expected error.
