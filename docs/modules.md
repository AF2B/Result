# Modules

Take the core and only the modules you use. Every artifact has the group `io.github.af2b` and the same version.

## Align the versions

`result-bom` arrives in version 9. Import it once, and declare the modules without a version, so they never drift apart:

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>io.github.af2b</groupId>
      <artifactId>result-bom</artifactId>
      <version>9</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <dependency>
    <groupId>io.github.af2b</groupId>
    <artifactId>result</artifactId>
  </dependency>
  <dependency>
    <groupId>io.github.af2b</groupId>
    <artifactId>result-spring-boot</artifactId>
  </dependency>
</dependencies>
```

With Gradle, `implementation(platform("io.github.af2b:result-bom:9"))`. The BOM manages only the Result modules, not the libraries they work with, such as Spring or Jackson.

## Every module


| Artifact | What it adds | Java module | Since |
|---|---|---|---|
| [`result`](getting-started.md) | `Result` and its helpers, without dependencies | `io.github.af2b.result` | 1 |
| [`result-bom`](modules.md#align-the-versions) | the version of every module, imported in dependency management | none, a POM | 9 |
| [`result-spring-boot`](spring-boot.md) | Spring Boot auto-configuration of the Spring MVC or WebFlux module, and springdoc schemas | `io.github.af2b.result.spring.boot` | 6 |
| [`result-spring`](spring-boot.md) | Spring MVC responses, errors as RFC 9457 problem details; `RestClient` responses read back as results | `io.github.af2b.result.spring` | 4 |
| [`result-webflux`](spring-boot.md) | Spring WebFlux responses, the same as Spring MVC; `WebClient` responses read back as results | `io.github.af2b.result.webflux` | 6 |
| [`result-spring-tx`](spring-boot.md) | Spring transactions rolled back when a method returns an error | `io.github.af2b.result.spring.tx` | 7 |
| [`result-spring-kafka`](kafka.md) | Spring for Apache Kafka listeners, errors sent to a dead-letter topic without retries | `io.github.af2b.result.spring.kafka` (automatic module) | 9 |
| [`result-spring-batch`](batch.md) | Spring Batch item processors, the items of errors skipped and handed to a listener | `io.github.af2b.result.spring.batch` | 9 |
| [`result-jaxrs`](jakarta-rest.md) | Jakarta REST responses, for Jersey, RESTEasy or Quarkus | `io.github.af2b.result.jaxrs` | 6 |
| [`result-javalin`](javalin.md) | Javalin responses, errors as RFC 9457 problem details | `io.github.af2b.result.javalin` | 9 |
| [`result-slf4j`](logging.md) | SLF4J events for errors, with their type and without their content unless asked | `io.github.af2b.result.slf4j` | 9 |
| [`result-grpc`](grpc-and-graphql.md) | gRPC calls answered from a result, failed calls read as one | `io.github.af2b.result.grpc` | 7 |
| [`result-graphql`](grpc-and-graphql.md) | GraphQL Java fields answered from a result, for Spring for GraphQL too | `io.github.af2b.result.graphql` | 7 |
| [`result-http`](http-clients.md) | the HTTP client of the JDK: a response read as a success or a typed error | `io.github.af2b.result.http` | 9 |
| [`result-jackson3`](json.md) | JSON with Jackson 3 | `io.github.af2b.result.jackson3` | 3 |
| [`result-jackson`](json.md) | JSON with Jackson 2 | `io.github.af2b.result.jackson` | 3 |
| [`result-validation`](validation-and-vavr.md) | Jakarta Validation violations as a result | `io.github.af2b.result.validation` | 4 |
| [`result-resilience4j`](resilience-and-metrics.md) | Resilience4j retries and circuit breakers driven by errors | `io.github.af2b.result.resilience4j` | 7 |
| [`result-micrometer`](resilience-and-metrics.md) | Micrometer counters and observations of successes and errors by error type | `io.github.af2b.result.micrometer` | 7 |
| [`result-kotlin`](kotlin.md) | Kotlin extensions: nullable reads, `kotlin.Result`, a `binding` block and coroutines | `io.github.af2b.result.kotlin` | 6 |
| [`result-vavr`](validation-and-vavr.md) | conversions to and from the `Either`, `Try` and `Validation` of Vavr | `io.github.af2b.result.vavr` | 4 |
| [`result-assertj`](testing.md) | AssertJ assertions, for the test scope | `io.github.af2b.result.assertj` | 3 |
| [`result-jqwik`](testing.md) | jqwik arbitraries, for property tests | `io.github.af2b.result.jqwik` | 4 |
| [`result-errorprone`](testing.md) | Error Prone checks that catch misuses at compile time | `io.github.af2b.result.errorprone` (automatic) | 7 |

With Java modules, add `requires io.github.af2b.result;` to `module-info.java`, or the module of the artifact you use. Each extra module requires the core and its library transitively.

A module does not bring the framework it connects to, except where its guide says so. The versions it works with are in [Versions and compatibility](compatibility.md).
