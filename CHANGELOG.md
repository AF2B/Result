# Changelog

The format follows [Keep a Changelog](https://keepachangelog.com/). Versions are whole numbers: v1, v2, v3. A version breaks code written against the one before it only when its notes have a `### Breaking` section; [Versions and compatibility](docs/compatibility.md) describes the policy.

## [Unreleased]

## [9] - 2026-12-18

### Added

- `result-assertj`: `hasRootError` and `hasRootErrorSatisfying` check the error inside every `ErrorContext` of a failure, whatever steps the contexts name.
- `result-kotlin`: `ensure` and `ensureNotNull` inside a `binding` block leave it with an error when a condition does not hold or a value is `null`.
- `ErrorContext.rootOf` finds the error inside any number of contexts, for code that tells errors apart by their class. The integrations use it to describe an error in a context by the error it wraps.
- `Result.traverseAllAsync` starts an asynchronous step for every item and keeps every error, as `sequenceAllAsync` does for stages already started.
- `NonEmptyList.toNonEmptySet` reads the distinct elements of a list as a set that is never empty, in the order of their first occurrence.
- `ResultStages.context` records what was running when the error of a stage happened.
- `ResultStages.orElse` tries an alternative that answers at once when a stage completes with an error.
- `result-kotlin`: `combineAll` on a `Flow` of results collects the whole flow and keeps every error.
- `result-kotlin`: `combineAll` turns a list of results into one and keeps every error, as `Result.sequenceAll` does.
- `ResultStages.recover(stage, errorCase, recovery)` recovers from one case of a sealed error once the stage completes, as `Result.recover(errorCase, recovery)` does now.
- `result-assertj`: `hasErrorSatisfying(type, requirements)` checks the case of an error, then runs assertions on its fields as that case, without a cast.
- `Result.recover(errorCase, recovery)` turns one case of a sealed error into a success and keeps the other cases, such as a member not found that becomes a guest.
- `result-vavr`: `fromCombined` and `toCombined` convert the `Validation<Seq<E>, T>` that Vavr combines to and from a result that keeps every error in a `NonEmptyList`.
- `result-errorprone`: `IgnoredResult` warns when a call of the application returns a result that nobody reads, such as `members.save(member);`, or that a lambda or a method reference throws away, such as `members.forEach(this::save)`. A `CompletionStage` of a result that is ignored is reported too. Methods annotated with `@CanIgnoreReturnValue`, and calls verified or stubbed through Mockito, are left alone.
- `NonEmptyList.prepend` puts one element before the others, as `append` puts one after them.
- `result-grpc`: `GrpcResults.attemptAsync` makes a unary call with an asynchronous stub and gives its answer, or the `Status` of a failed call, as the stage of a result.
- `result-assertj`: `hasErrorInstanceOf` checks the case of an error, such as one record of a sealed interface, without comparing its fields.
- `result-micrometer`: `ResultObservation` runs a step, now or later, inside a Micrometer observation tagged with `outcome` and `error.type`, so the timers and spans of an application tell a returned error from a success.
- `result-webflux`: `ProblemMapper.localized` translates problems as in Spring MVC, in the locale of each exchange.
- `result-spring`: `ProblemMapper.localized` translates the title and the detail of problems with a `MessageSource`, in the locale of the request, under the message codes that Spring uses for its own exceptions; an error in an `ErrorContext` takes the codes of the error it wraps.
- `result-spring-batch`: `BatchResults.processor` lets an item processor return a result, a fault-tolerant step skips the items whose result is an error up to its skip limit, and the skip listener of `BatchResults.onError` receives each of them with its error.
- `result-slf4j`: `ResultLog` logs the errors of results as structured SLF4J events that hold the type of the error under `error.type`, and leave its content out unless a function gives a text that may be read, so personal data in an error stays out of the logs.
- `result-javalin`: `JavalinResults` turns a Javalin 7 handler that returns a result, now or later, into a handler that answers the value as JSON and the error as the problem detail that an `ErrorMapper` gives, with its instance and extension members. A `Problem` has the status of a client or a server error, so an error never answers as a success or a redirection.
- `result-spring-kafka`: a listener returns its errors as a result with `KafkaResults.requireOk` or `KafkaResults.listener`, a batch listener of `KafkaResults.batchListener` stops at the record of the first error so that only that record goes to the dead letters, and the error handler of `KafkaResults.deadLetters` sends the record of an error to the dead-letter topic without retrying it, with the class name of the error in the `result_error_type` header, that of the wrapped error for an `ErrorContext`. The Kafka clients name no module, so the jar is the automatic module `io.github.af2b.result.spring.kafka`.
- `result-spring` and `result-webflux`: `ResultExchanges.toResult` reads a response of a `RestClient` or a `WebClient` as a result, and a `ProblemReader` turns the problem detail of a failed response into a typed error. The `WebClient` reads the extension members of the problem, which the JSON decoder of WebFlux drops. A failed response whose body is not a readable problem, such as truncated JSON, still becomes the error of its status, as does a problem whose status is not an HTTP status code.
- `result-http`: `HttpResults` reads a response of the HTTP client of the JDK as a result, the body of a success as the value and the body of any other response as the error, and `send` and `sendAsync` return a request that gets no response as an error; cancelling the future of `sendAsync` cancels the exchange.
- Guides for every module in `docs/`, with examples that the build compiles and, where a guide shows an output, runs.
- An example API in `examples/` enrolls members with Spring Boot and answers its errors as problem details; its tests call it over HTTP.
- A [site](https://af2b.github.io/Result/) with the guides, a search and a page that shows what the compiler says when an error is added.
- `result-kotlin`: `combine` and `combineAll` on a `Sequence` of results; `combine` stops computing the sequence at the first error.
- `Result.traverseAll` and `Result.sequenceAll` take a `Stream`, as `traverse` and `sequence` do.
- `result-bom` manages the version of every module: an application imports it once and declares the modules without a version.
- `result-jqwik`: `ResultArbitraries.errorContexts` and `partitions` generate an `ErrorContext` and a `Partition`, and jqwik generates `@ForAll` parameters of both types.

### Changed

- The README is an introduction; the reference, the compatibility policy and the benchmark moved to `docs/`, and the release process to `CONTRIBUTING.md`.

### Fixed

- `result-jaxrs`: a `204 No Content` answer for `Unit` no longer carries the `Content-Type` of the resource method, since it has no body.
- `NonEmptyList.zip` calls the combiner in the order of the positions, head first, as `map` does, instead of the head last.
- `result-spring-batch`: an error listener interrupted with `InterruptedException` still fails the step, and now leaves the thread interrupted.
- `result-jaxrs`: `ErrorMapper.webApplicationExceptions()` answers a `WebApplicationException` whose status is not a client or a server error, such as a `RedirectionException`, with `500 Internal Server Error`, so an error never answers as a success or a redirection.
- `Result.traverseAsync`, `traverseAllAsync` and `ResultStages.traverseFailFast` cancel every stage started before a step fails, and rethrow that failure, even when a stage cannot be turned into a `CompletableFuture`: its `UnsupportedOperationException` is added as suppressed.
- `result-javalin`: a `204 No Content` answer for `Unit` no longer carries the default `Content-Type` of Javalin, since it has no body.
- `result-errorprone`: `NestedResult` also reports `ResultStages.map` with a function that returns a result, and offers `ResultStages.flatMap` as the fix when the errors match.
- `ErrorContext.describe` reads a context inside a context, as `context` called twice gives, as one trail instead of printing the inner context as a record.
- `result-micrometer` and `result-slf4j` name an error wrapped in an `ErrorContext` by the error it wraps, instead of `ErrorContext` for every such error.
- `ErrorMapper.httpResponseExceptions()` of `result-javalin` and `ErrorMapper.webApplicationExceptions()` of `result-jaxrs` describe an error wrapped in an `ErrorContext` by the error it wraps, instead of answering `500 Internal Server Error`.
- `ProblemMapper.responseStatuses()` and `errorResponses()`, in `result-spring` and `result-webflux`, describe an error wrapped in an `ErrorContext` by the error it wraps, instead of answering `500 Internal Server Error`. The steps of the context are not shown to the client.
- A `NonEmptyList` built without a tail, or a `Partition` without values or errors, throws a `NullPointerException` that names the missing argument, as the rest of the API does.
- `result-jaxrs`: `Problem.response` titles a status without a reason phrase, such as a custom `499`, with its code (`HTTP 499`) instead of failing on the missing title.
- `result-validation`: `BeanValidation.validate` sorts two constraints of one property that share a message by their class, so the list of violations no longer changes from one run to the next.
- The documentation installs the last release: the build fails when it names another version, and the release workflow updates it.
- `ResultObservation.observeAsync` records the failure of a dependent stage, not the `CompletionException` that wraps it, so the observation's error names what failed.
- `result-jackson` and `result-jackson3` ship the GraalVM reachability metadata of `NonEmptyList`, which Jackson builds by reflection: reading one in a native image no longer fails with `Cannot construct instance`.
- `result-spring` and `result-webflux`: `ProblemMapper.errorResponses` and `responseStatuses` answer `500` for an error whose status is not an error, such as a `ResponseStatusException` of a redirect, instead of a success or a redirect with a problem body, as `result-jaxrs` and `result-javalin` do.
- `result-resilience4j`: a retry built by `ResultRetries.retryingErrors` returns the value of a step that gives no result, instead of failing with a `ClassCastException`, as the circuit breaker of `ResultCircuitBreakers` already did.
- `result-spring-boot` logs a warning at startup when the application declares `ProblemMapper` beans of one error type and none of `Object`, instead of answering every error with the default problems without a word.
- `result-jaxrs` writes the value of a result with the type that the resource method declares, so a `Result<List<Pet>, E>` keeps the Jackson type ids of its elements, as Spring MVC and WebFlux already do.
- `result-jackson` and `result-jackson3` write and read an `ErrorContext` and a `Partition` in a GraalVM native image, as they already did a `NonEmptyList`: they ship their reflection metadata.
- `result-errorprone`: `IgnoredResult` no longer reports a call that a test expects to throw, inside `assertThrows`, `assertThatThrownBy` or a `try` block that ends with `fail()`, as Error Prone does for its own check.

## [8] - 2026-12-14

### Added

- `NonEmptyList.of(head, tail...)` and `NonEmptySet.of(first, rest...)` build a collection of several elements in one call.
- `result-jqwik`: `ResultArbitraries.nonEmptySets` and `nonEmptyMaps`, and `@ForAll` parameters of type `NonEmptySet` and `NonEmptyMap`.
- `result-jackson` and `result-jackson3`: `ResultModule` reads a `NonEmptySet` from a JSON array and writes and reads a `NonEmptyMap` as a JSON object, rejecting an empty or `null`-holding one.
- `NonEmptyMap.filter` keeps the entries that match a predicate on the key and the value, or gives an empty optional when none matches.
- `result-assertj`: `ResultAssert.extractingValue` and `extractingError` check the case of the result, then go on with the AssertJ assertions on its value or error.

### Changed

- `Result.traverseAll` and `sequenceAll` split the results into values and errors in one pass, and `NonEmptyList.from` no longer builds streams: collecting every error of a batch allocates about 60% less.

### Fixed

- `result-spring-boot`: with springdoc, an endpoint that returns a `Result<Unit, E>`, alone or in a `ResponseEntity`, a `CompletableFuture` or a `Mono`, is documented as `204 No Content` with no body, as it answers, instead of `200 OK` with a body of `Unit`.
- `result-webflux`: the value of a success is written in the type the method declares, as `result-spring` does, so a `Result<List<Pet>, E>` of a polymorphic `Pet` keeps the type ids of its elements; it was written as a plain object, which drops them.
- `result-spring-boot`: the test slices `@WebMvcTest` and `@WebFluxTest` now apply its configuration. A controller that returns a result was answered there as a plain object, an error included, with `200 OK` or `406 Not Acceptable` instead of its problem detail.
- `result-spring-boot`: the test slice `@JsonTest` now has the `ResultModule` of `result-jackson3`, as the application has, so a test of the JSON of a body that holds a result sees `{"ok": value}` or `{"err": error}`.
- `result-spring-boot`: with `result-jackson3`, the JSON mapper of the application now has its `ResultModule`, so a result inside a body is written as `{"ok": value}` or `{"err": error}` and can be read, instead of being written as a bean with `ok`, `err` and `value` properties.
- `result-spring`: a result is answered before Spring picks a converter for it, as `result-webflux` does. An error reaches a client that accepts only HTML or plain text as `application/problem+json`, not as an empty `406 Not Acceptable`; a value is written in the type the method produces, so a `Result<String, E>` of a `text/plain` method no longer fails with `500`, and a `Result<byte[], E>` is sent as its bytes, not as Base64 JSON. The advice must be a bean of the web application context for this; a subclass that overrides `beforeBodyWrite` no longer sees the results answered this way.
- `ResultStages.sequenceFailFast` and `traverseFailFast` cancel the stages left when the stage they give is cancelled or completed early, as by `orTimeout`, instead of letting them run on unobserved.
- `result-jackson3`: a `Result` or a `NonEmptyMap` written with a type id, by `@JsonTypeInfo` or by default typing, is written and read back instead of failing with "Type id handling not implemented"; a type id naming `Ok` or `Err` admits only the field of that case.
- `Result.traverseAsync` cancels the stages it already started when the function throws or gives `null` for a later item, as `ResultStages.traverseFailFast` does, instead of leaving them to run on unobserved.
- `result-errorprone`: `ResultSwitchDefault` reports a branch whose pattern matches every result without a guard, such as `case Result<?, ?> any` or `case Object any`, which hides a missing case as a `default` does.
- `result-jackson`: a `Result` or a `NonEmptyMap` written with a type id, by `@JsonTypeInfo` or by default typing as cache serializers use, is written and read back instead of failing with "Type id handling not implemented"; a type id naming `Ok` or `Err` admits only the field of that case.
- `NonEmptyList` iterates without copying its elements: a `for` loop over a list of 1,000 elements allocated about 16 KB, and now allocates a single iterator.
- `result-spring-tx`: `ResultRollbackAdvisor` rolls back a transactional method that implements a generic method returning a result, such as `R run()` of an interface whose `R` is a result, instead of committing its error.
- `result-assertj`: `hasValue` and `hasError` compare arrays element by element, as AssertJ does, so a `Result<byte[], E>` passes against an equal array instead of failing on identity.
- `result-spring`: a result returned inside a `ResponseEntity` is answered like a returned result, keeping the status and headers of the entity on a value, instead of failing with `500` or writing the result itself.
- `result-webflux`: a result returned inside a `ResponseEntity`, or a `Mono` of one, is answered like a returned result, keeping the status and headers of the entity on a value, instead of writing the result itself.
- A `NonEmptySet` or `NonEmptyMap` read with Java serialization owns a copy of its elements: a forged stream could keep a reference to them and empty the collection afterwards.
- `result-spring` and `result-webflux`: a success keeps the status of the `@ResponseStatus` of its method or controller, such as `201 Created`, instead of `200 OK`.

## [7] - 2026-12-12

### Added

- `result-spring-tx`: a `@Transactional` method that returns an error rolls back, through `ResultRollbackAdvisor`; `ResultTransactions.execute` does the same without annotations. `result-spring-boot` configures the advisor.
- `result-resilience4j`: `ResultRetries` retries a step on chosen errors and `ResultCircuitBreakers` counts them as failures.
- `result-grpc`: `GrpcResults.complete` answers a unary call from a result and `attempt` reads a failed call as a `Status`.
- `result-graphql`: `GraphQLResults.toFetcherResult` answers a field of GraphQL Java, or of Spring for GraphQL, from a result.
- `result-micrometer`: `ResultMeter` counts successes and errors by error type.
- `result-errorprone`: the Error Prone checks `ResultOfVoid`, `NestedResult` and `ResultSwitchDefault`.
- `result-kotlin`: `suspendBinding` for suspending code, and `combine` on a `Flow` of results.
- `NonEmptySet` and `NonEmptyMap`, which hold at least one element in order of addition.
- `Result.context` and `ErrorContext`, which record the steps that were running when an error happened.
- `ResultStages.sequenceFailFast` and `traverseFailFast`, which answer the first error to complete and cancel the other stages.
- An example application in `examples/` closes a pre-invoice with retries, metrics and error context; `make examples` runs it.
- `make bench-alloc` and a CI step fail when an operation allocates more bytes than its baseline.
- `make native` also runs the Resilience4j, gRPC and Micrometer modules in a native image.

### Fixed

- `result-kotlin` ships a module descriptor: on the module path it is a named module that brings the Kotlin standard library, instead of an automatic module.
- The class paths written for the scripts no longer hold test dependencies.
- The README installs the latest published version.

## [6] - 2026-12-09

### Added

- `result-webflux`: controllers of Spring WebFlux return a `Result` or a `Mono` of one, with the same answers as `result-spring`.
- `result-spring-boot`: Spring Boot 4 configures `result-spring` or `result-webflux` by itself, and springdoc describes the value of a success instead of the `Result`.
- `result-jaxrs`: resource methods of Jakarta REST 4 return a `Result`; an error answers the `Response` of an `ErrorMapper`, by default an RFC 9457 `Problem`.
- `result-kotlin`: `getOrNull`, `errorOrNull`, `toResult`, `toKotlinResult`, `combine` and the `binding` block for Kotlin 2.3 and newer.
- `ProblemMapper.responseStatuses()` in `result-spring`, which reads `@ResponseStatus` on the class of an error.
- `Result.zip` for three to eight results, stopping at the first error.
- `ResultStages`, which chains `CompletionStage`s of results: `map`, `mapError`, `flatMap`, `compose`, `recover` and `orElseCompose`.
- `NonEmptyList.sorted`, `distinct`, `zip` and `groupBy`.
- `make compat` and a CI job run the tests against the oldest supported version of each library; the README lists them.

### Changed

- Dependabot groups its updates into one pull request per ecosystem and directory.

## [5] - 2026-12-08

### Added

- A written versioning and compatibility policy in the README: what counts as a break, how a break is announced and deprecated first, and which versions get fixes.
- `result-spring` runs in its tests inside a Spring Boot 4.2 application with an embedded Tomcat, called over HTTP. The tests cover controllers that return a `CompletableFuture` of a result too.

### Changed

- The nullness annotations come from JSpecify 1.0.1.

## [4] - 2026-11-29

### Added

- `result-spring`: controllers of Spring MVC return a `Result`, which answers the value, `204 No Content` for `Unit`, or the RFC 9457 problem detail of the error with its status. `ResultResponses` builds the same responses as a `ResponseEntity`.
- `result-validation`: `BeanValidation.validate` gives the Jakarta Validation violations of a bean as a result, sorted by property path.
- `result-vavr`: conversions between a result and the `Either`, `Try` and `Validation` of Vavr.
- `result-jqwik`: jqwik generates `@ForAll` parameters of type `Result` and `NonEmptyList`; `ResultArbitraries` builds them explicitly.
- `isOk`, `isErr`, `ifOk`, `ifErr` and `ifOkOrElse`, to test a result and act on it at the end of a chain.
- `mapBoth`, `swap`, `errorOptional`, `Result.flatten` and `Result.ofNullable`.
- `zipAll` for six, seven and eight results, with `Function6`, `Function7` and `Function8`.
- `sequenceAsync`, `sequenceAllAsync` and `traverseAsync`, which wait for many `CompletionStage`s and keep the order given.
- `NonEmptyList.flatMap`, `filter`, `append`, `last`, `stream` and the `toNonEmptyList` collector.
- Results, `NonEmptyList` and `Partition` are serializable when what they hold is.
- The examples of the Javadoc are regions of the tests, so they compile and pass with every build.
- `ComparisonBenchmark`, which measures one rule written with `Result`, Vavr `Either`, an exception and `Optional`; the README shows its numbers.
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
