# Contributing

## Before coding

Open an issue first for a new operation or a change of behaviour, so the design can be agreed on before the work.

## Rules

- Every `switch` over a result is exhaustive and has no `default`.
- Values and errors are never `null`.
- The core gets no runtime dependency; a library goes in a module of its own (see Modules).
- Every public type and method has Javadoc for each parameter, return value and exception. An example in the Javadoc is a `{@snippet}` that points at a region of a test in the `snippets` package of the module, so that it compiles and runs.
- Every change comes with tests. `make mutation` must keep every mutant killed.

## Checks

Requirements: JDK 21 or newer and `make`.

```bash
make format
make check
make mutation
```

`make check` compiles with Error Prone and NullAway, where any warning fails, runs the tests, builds the Javadoc, compiles the examples of `README.md` and uses the jars as a consumer would. `make reproducible`, `make native` and `make fuzz-build` run in CI too, along with CodeQL and a ClusterFuzzLite run on every pull request.

A change that claims to be faster or to allocate less comes with numbers from `make bench`.

## Modules

The core, `result/`, depends on nothing. Code that needs a library goes in its own module next to it, such as `result-jackson/` or `result-spring/`, and the root `pom.xml` lists every module and holds every version. A new module is also added to `scripts/modules.sh`, which the release scripts read, and to `scripts/check-consumer.sh`.

## Compatibility

`make check` compares the API with the last release and fails on a break. A break needs a reason: set `api.breakOnChange` to `false` in the root `pom.xml` and describe the break in `CHANGELOG.md`.

## Commits

Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/), in English and in the imperative: `fix: keep the interrupt flag in attempt`.

## Changelog

Add a line under `[Unreleased]` in `CHANGELOG.md` for every change a user can notice.
