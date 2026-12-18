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

`make check` compiles with Error Prone and NullAway, where any warning fails, runs the tests, builds the Javadoc, checks the examples of `README.md` and `docs/`, uses the jars as a consumer would, and checks that `result-bom` manages every module. `make reproducible`, `make native` and `make fuzz-build` run in CI too, along with CodeQL and a ClusterFuzzLite run on every pull request.

A change that claims to be faster or to allocate less comes with numbers from `make bench`. A change that allocates more on purpose runs `make bench-baseline` and says why in its description; otherwise `make bench-alloc` fails in CI.

## Commands

| Command | What it does |
|---|---|
| `make build` | compiles; any warning fails |
| `make test` | runs the tests, property tests included |
| `make mutation` | runs mutation testing; a surviving mutant fails |
| `make compat` | runs the tests against the oldest supported version of each library |
| `make bench` | runs the JMH benchmarks with the allocation profiler; `BENCH_ARGS=ComparisonBenchmark` runs only the comparison of the performance page |
| `make bench-alloc` | fails when an operation allocates more bytes than `benchmarks/allocation-baseline.json`, taken with JDK 25 |
| `make bench-baseline` | rewrites the allocation baseline from a run on this JDK, when a rise is meant |
| `make fuzz-build` | builds the Jazzer fuzz targets of `fuzz/` and runs them on their seeds; ClusterFuzzLite fuzzes them in CI |
| `make examples` | builds the example application of `examples/` and runs its tests |
| `make format` | formats the code with google-java-format, and the Kotlin code with ktfmt |
| `make lint` | fails on unformatted code |
| `make docs` | builds the Javadoc; any warning fails |
| `make check` | compiles with Error Prone and NullAway, tests, builds the jars Maven Central receives, checks the examples of the documentation, uses the jars as a consumer and checks that the BOM manages every module |
| `make reproducible` | builds every jar twice and fails unless both builds are identical |
| `make native` | runs the JSON, Resilience4j, gRPC and Micrometer modules in a GraalVM native image; needs `native-image` |
| `make site` | builds the site from `docs/` into `target/site`; needs [Babashka](https://babashka.org) |
| `make site-check` | tests the site: the logo on every page, every internal link, every guide listed |
| `make site-serve` | builds the site and serves it at `http://localhost:8000` |
| `make install` | installs every module in the local Maven repository |
| `make release TAG=v1` | uploads to Maven Central |
| `make github-release TAG=v1` | publishes the GitHub release with the notes of `CHANGELOG.md` |
| `make clean` | removes build output |

## Documentation

The guides are the Markdown files of `docs/`. `make check` keeps their examples true:

- a block that opens with ` ```java ` compiles, and the blocks of one guide share a class, so a later block uses the types of an earlier one;
- a guide with a `main` method runs, and must print its ` ```text output ` blocks;
- a block that opens with ` ```java from=path/to/File.java ` quotes that file, and fails when the file changes;
- ` ```java ignore ` skips the checks, for code that is meant not to compile;
- an installed version is the last release, or the next version for an artifact that `docs/modules.md` lists as new in it.

[The site](https://af2b.github.io/Result/) is these same guides, built by `site/` and published from `main`. Its navigation comes from the tables of `docs/README.md`, so a new guide needs a line there, and the code on its home page comes from the guides. `site/static/tokens.css` and the fonts are copies from the Borba Design System; do not edit them here.

## Modules

The core, `result/`, depends on nothing. Code that needs a library goes in its own module next to it, such as `result-jackson/` or `result-spring/`, and the root `pom.xml` lists every module and holds every version. A new module is also added to `scripts/modules.sh`, which the release scripts read, to `scripts/check-consumer.sh`, and to the dependency management of `result-bom/pom.xml`, which `make check` compares with `scripts/modules.sh`. When it needs a library the others do not, its oldest supported version goes into `OLDEST` in the `Makefile` and into the table of `docs/compatibility.md`.

`result-kotlin` is written in Kotlin and formatted with ktfmt. Its Javadoc jar comes from Dokka, in the `release` profile.

## Compatibility

`make check` compares the API with the last release and fails on a break. [Versions and compatibility](docs/compatibility.md) lists what counts as a break, including changes the check cannot see, such as documented behaviour or the serialized form.

A break needs a reason and a notice. The API that goes away is first marked `@Deprecated(forRemoval = true)` in a released version, with its replacement in the Javadoc. To remove it, set `api.breakOnChange` to `false` in the root `pom.xml` and describe the break and how to migrate in a `### Breaking` section of `CHANGELOG.md`.

## Commits

Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/), in English and in the imperative: `fix: keep the interrupt flag in attempt`.

## Changelog

Add a line under `[Unreleased]` in `CHANGELOG.md` for every change a user can notice.

## Releasing

Every release attaches the signed jars, poms and CycloneDX SBOMs of every module to its GitHub release, and the jars carry a [build provenance attestation](https://github.com/AF2B/Result/attestations), which `gh attestation verify result-N.jar --repo AF2B/Result` checks. The build is reproducible: the same sources give the same jars, byte for byte. Releases go to [Maven Central](https://central.sonatype.com/artifact/io.github.af2b/result) under the `io.github.af2b` namespace. The `release` workflow signs them with a GPG key and reads the repository secrets `CENTRAL_USERNAME`, `CENTRAL_PASSWORD` (a portal token), `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE`.

For each release:

1. Set a version without `-SNAPSHOT` in every `pom.xml`, move the `[Unreleased]` notes of `CHANGELOG.md` under `## [N] - date`, and merge into `main`. The GitHub release takes its notes from that section.
2. Wait until CI passes on `main` for the merged commit, then push the tag `vN`. The `release` workflow checks that every CI job passed on that commit, waiting while it runs, and publishes nothing otherwise. It then uploads the artifact and publishes the GitHub release.
3. Confirm the publication in the portal. A published version cannot be changed or removed.
4. Merge the pull request the workflow opens to move to the next `-SNAPSHOT` version and compare the API with the release. Close and reopen it first, so CI runs.

`make check` fails when a change breaks code written against the last release. To break the API on purpose, set `api.breakOnChange` to `false` in `pom.xml` and explain the break in `CHANGELOG.md`; the next-version pull request turns the check back on.
