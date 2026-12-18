# Versions and compatibility

Versions are whole numbers: v1, v2, v3. Every artifact of a release has the same number, and the Maven version is that number without the `v`, such as `4`.

A new version keeps code written against the version before it working: it still compiles, and jars built against the older version still link. Every build checks this with japicmp, which compares each artifact with the last release and fails on any source or binary incompatibility. Review catches the breaks a tool cannot see.

A break is any of these:

- removing or renaming a public type, method or field of an exported package, or changing its signature;
- changing documented behaviour, such as the exception a method throws or the JSON a module writes and reads;
- changing the serialized form of a serializable type;
- raising the minimum Java version, now 21, or the major version of a library that a module needs, such as Jackson, Spring or Vavr.

Each module supports these versions of its libraries and newer ones in the same major version. `make compat` runs the tests against the oldest of them, in CI too:

| Library | Oldest supported |
|---|---|
| Jackson 2 | 2.20.0 |
| Jackson 3 | 3.0.0 |
| Spring Framework | 7.0.0 |
| Spring Boot | 4.0.0 |
| springdoc-openapi | 3.0.0 |
| Jakarta Validation, Hibernate Validator | 3.1.0, 9.0.0 |
| Vavr | 1.0.0 |
| Jakarta REST (tested with Jersey) | 4.0.0 |
| Kotlin | 2.3 |
| jqwik | 1.9.0 |
| AssertJ | 3.25.0 |
| kotlinx-coroutines | 1.8.0 |
| Resilience4j | 2.0.0 |
| gRPC | 1.60.0 |
| GraphQL Java | 22.0 |
| Micrometer | 1.13.0 |
| Javalin | 7.0.0 |
| Spring for Apache Kafka | 4.0.0 |
| Spring Batch | 6.0.0 |
| SLF4J | 2.0.0 |

The policy does not cover packages that a module does not export, the text of `toString` and of exception messages, or the tests and benchmarks.

A break ships this way:

1. The API that goes away is first marked `@Deprecated(forRemoval = true)`, with its replacement in the Javadoc, in at least one released version.
2. The break lands in a later version whose notes in `CHANGELOG.md` have a `### Breaking` section that lists every break and how to migrate.
3. The only exception is a security fix that cannot be made otherwise. Its notes say so.

Only the latest version receives fixes, security fixes included, and fixes are not backported (see [SECURITY.md](../SECURITY.md)). A version without a `### Breaking` section replaces the one before it without changes, so upgrading is how to get a fix.
