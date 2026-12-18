# Guides

Start with [Getting started](getting-started.md). Each guide solves one problem with code that the build compiles, and runs where the guide shows an output.

The guides follow the main branch. What the [changelog](https://github.com/AF2B/Result/blob/main/CHANGELOG.md) lists under *Unreleased* arrives in the next version; the latest published version is 8.

## Learn

| Guide | Read it to |
|---|---|
| [Getting started](getting-started.md) | install the library, return a result and handle every case |
| [Reading a result](reading-results.md) | choose between `switch`, `fold`, `getOrElse` and the others |
| [Chaining steps](chaining-steps.md) | run each step only when the one before it succeeded |
| [Keeping every error](keeping-every-error.md) | validate a form or a file and report all the problems |
| [Designing errors](designing-errors.md) | choose the error type of a module, and how much detail it carries |
| [Asynchronous steps](asynchronous-steps.md) | chain steps on other threads, and wait for all or stop at the first error |
| [Moving from exceptions](moving-from-exceptions.md) | change a code base that throws, one module at a time |
| [Closing a pre-invoice](closing-a-pre-invoice.md) | see the parts together in an example application |

## Connect

| Guide | Covers |
|---|---|
| [Spring Boot](spring-boot.md) | Spring MVC, WebFlux, transactions, OpenAPI and tests |
| [Jakarta REST](jakarta-rest.md) | Jersey, RESTEasy and Quarkus |
| [Javalin](javalin.md) | Javalin 7 handlers |
| [HTTP clients](http-clients.md) | the HTTP client of the JDK, `RestClient` and `WebClient` |
| [Kafka](kafka.md) | Spring for Apache Kafka listeners and dead-letter topics |
| [Spring Batch](batch.md) | item processors that return results, invalid items skipped |
| [JSON](json.md) | Jackson 2 and Jackson 3 |
| [Kotlin](kotlin.md) | `binding`, nullable values and coroutines |
| [gRPC and GraphQL](grpc-and-graphql.md) | unary calls and fields |
| [Retries and metrics](resilience-and-metrics.md) | Resilience4j, Micrometer counters and observations |
| [Logging](logging.md) | SLF4J events that name the error and leave its content out |
| [Jakarta Validation and Vavr](validation-and-vavr.md) | bean violations, `Either`, `Try` and `Validation` |
| [Testing](testing.md) | AssertJ, jqwik and Error Prone checks |

## Look up

| Page | Has |
|---|---|
| [Modules](modules.md) | every artifact and the guide that shows it |
| [Operations](operations.md) | every method by what it does |
| [Performance](performance.md) | the cost of a result next to an exception |
| [Versions and compatibility](compatibility.md) | the oldest supported libraries and what counts as a break |
