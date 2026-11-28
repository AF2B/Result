# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/), and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- `Result<T, E>` as sealed records, with `ok`, `err`, `fromOptional`, `attempt` and `attemptRun`.
- `map`, `mapError`, `mapErrorTo`, `flatMap`, `zip`, `filter`, `peek`, `peekError`, `orElse`, `recover`, `fold`, `getOrElse` and `toOptional`.
- `traverse` and `sequence`, which stop at the first error.
- `traverseAll`, `sequenceAll`, `zipAll` and `partition`, which keep every error.
- Stream collectors `toResultList` and `toPartition`.
- `Unit`, `NonEmptyList` and `Partition`.
- JSpecify nullness annotations.

### Fixed

- `attempt` fails when the action returns `null`, instead of capturing the `NullPointerException` as an expected error.
