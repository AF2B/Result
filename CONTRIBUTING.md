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

A change that claims to be faster or to allocate less comes with numbers from `make bench`. A change that allocates more on purpose runs `make bench-baseline` and says why in its description; otherwise `make bench-alloc` fails in CI.

## Modules

The core, `result/`, depends on nothing. Code that needs a library goes in its own module next to it, such as `result-jackson/` or `result-spring/`, and the root `pom.xml` lists every module and holds every version. A new module is also added to `scripts/modules.sh`, which the release scripts read, and to `scripts/check-consumer.sh`. When it needs a library the others do not, its oldest supported version goes into `OLDEST` in the `Makefile` and into the table of the README.

`result-kotlin` is written in Kotlin and formatted with ktfmt. Its Javadoc jar comes from Dokka, in the `release` profile.

## Compatibility

`make check` compares the API with the last release and fails on a break. The README lists what counts as a break under "Versions and compatibility", including changes the check cannot see, such as documented behaviour or the serialized form.

A break needs a reason and a notice. The API that goes away is first marked `@Deprecated(forRemoval = true)` in a released version, with its replacement in the Javadoc. To remove it, set `api.breakOnChange` to `false` in the root `pom.xml` and describe the break and how to migrate in a `### Breaking` section of `CHANGELOG.md`.

## Commits

Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/), in English and in the imperative: `fix: keep the interrupt flag in attempt`.

## Changelog

Add a line under `[Unreleased]` in `CHANGELOG.md` for every change a user can notice.
