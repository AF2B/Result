# Spring Boot

A controller returns a `Result`. A success becomes the body of the response, and an error becomes an RFC 9457 problem detail with the right status. No controller builds a `ResponseEntity`, and no `@ExceptionHandler` is needed for expected errors.

The code of this page is an API that enrolls members in a contract. It lives in [`examples/`](../examples), where tests call it over HTTP and compare the answers shown here.

## Install

Add the starter module next to the module of your web stack. With Spring MVC:

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result-spring</artifactId>
  <version>8</version>
</dependency>
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result-spring-boot</artifactId>
  <version>8</version>
</dependency>
```

With WebFlux, use `result-webflux` in place of `result-spring`. Spring Boot 4.0 or newer is required.

## Return results from the controller

```java from=examples/src/main/java/io/github/af2b/result/examples/members/MemberController.java
  @GetMapping("/members/{id}")
  Result<Member, MemberError> find(@PathVariable("id") String id) {
    return members.find(id);
  }

  @PostMapping("/members")
  @ResponseStatus(HttpStatus.CREATED)
  Result<Member, MemberError> enroll(@RequestBody Enrollment enrollment) {
    return members.enroll(enrollment);
  }

  @DeleteMapping("/members/{id}")
  Result<Unit, MemberError> remove(@PathVariable("id") String id) {
    return members.remove(id);
  }
```

A success has the status of `@ResponseStatus`, or `200 OK` without one. `Unit` is a success without a value and answers `204 No Content`.

## Map each error once

Declare one `ProblemMapper<Object>` bean. A `ProblemMapper` of one error type, such as `ProblemMapper<OrderError>`, is not used for the controllers, and the application logs a warning at startup when it finds only those. The `switch` over the sealed error has no `default`, so a new error does not compile until you decide how it answers:

```java from=examples/src/main/java/io/github/af2b/result/examples/members/Problems.java
  @Bean
  ProblemMapper<Object> problemMapper(MessageSource messages) {
    ProblemMapper<Object> byDeclaration = ProblemMapper.responseStatuses();
    ProblemMapper<Object> english =
        error ->
            ErrorContext.rootOf(error) instanceof MemberError expected
                ? problem(expected)
                : byDeclaration.toProblem(error);
    return english.localized(messages, Problems::arguments);
  }

  // The arguments of the detail message of an error, such as the identifier of the member.
  private static Object @Nullable [] arguments(Object error) {
    return switch (ErrorContext.rootOf(error)) {
      case MemberError.NotFound(var id) -> new Object[] {id};
      case MemberError.AlreadyEnrolled(var id) -> new Object[] {id};
      default -> null;
    };
  }

  private static ProblemDetail problem(MemberError error) {
    return switch (error) {
      case MemberError.NotFound(var id) ->
          ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No member " + id);
      case MemberError.AlreadyEnrolled(var id) ->
          ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, id + " is already enrolled");
      case MemberError.Rejected(var violations) -> {
        var problem =
            ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid enrollment");
        problem.setProperty("violations", violations.map(Problems::message).toList());
        yield problem;
      }
    };
  }
```

Small services can skip the mapper. Without one, an error type carries its own status, and an error with no status answers a bare `500`, so nothing internal reaches the client:

```java
import io.github.af2b.result.Result;

sealed interface OrderError {}

@ResponseStatus(code = HttpStatus.NOT_FOUND, reason = "No such order")
record MissingOrder(String id) implements OrderError {}
```

An error wrapped by `context` answers as the error it wraps: the steps of the context name internal work, so they never reach the client. Nothing logs them for you; `trail()` gives them to a log of your own.

## Answer in the language of the client

`localized` translates the problems of a mapper with the messages of the application, in the locale of the request, as Spring does for its own exceptions:

```java
import io.github.af2b.result.spring.ProblemMapper;
import org.springframework.context.MessageSource;

@Bean
ProblemMapper<Object> localizedProblems(MessageSource messages) {
  return ProblemMapper.responseStatuses().localized(messages);
}
```

The codes are those of Spring, named after the binary name of the class of the error; an error wrapped by `context` takes the codes of the error it wraps. A message replaces the title or the detail; without one, the problem stays as the mapper gives it:

```properties
# messages_pt_BR.properties
problemDetail.title.com.example.MissingOrder=Pedido não encontrado
problemDetail.com.example.MissingOrder=Não há pedido {0}.
```

`localized(messages, error -> new Object[] {...})` gives the arguments of the detail, such as the `{0}` above. The example application does both: its mapper above is localized, and `messages_pt_BR.properties` answers `GET /members/M-999` with `Accept-Language: pt-BR` as `"title": "Membro não encontrado"` and `"detail": "Não há membro M-999."`. Its `application.properties` sets `spring.web.locale=en`, so a request without the header gets English whatever the language of the server. The locale is the one Spring MVC or Spring WebFlux takes from `Accept-Language`. In WebFlux, which binds no locale to the thread, the handler of results finds it when the bean is the translating mapper itself, as above, and not a mapper that calls it.

## Report every invalid field

The request checks its fields with `zipAll`, which keeps every violation:

```java from=examples/src/main/java/io/github/af2b/result/examples/members/Enrollment.java
  public Result<Member, NonEmptyList<Violation>> check() {
    return Result.zipAll(
        required("id", id),
        required("plan", plan).filter(PLANS::contains, Violation.UnknownPlan::new),
        required("startsOn", startsOn).flatMap(Enrollment::date),
        Member::new);
  }
```

The service turns the violations into one `MemberError`, then adds the member:

```java from=examples/src/main/java/io/github/af2b/result/examples/members/Members.java
  public Result<Member, MemberError> enroll(Enrollment enrollment) {
    return enrollment.check().<MemberError>mapError(MemberError.Rejected::new).flatMap(this::add);
  }
```

## What the client gets

Enroll a member with `POST /members`:

```json from=examples/src/test/java/io/github/af2b/result/examples/members/MembersApiTest.java
{"id": "M-001", "plan": "BASIC", "startsOn": "2026-12-01"}
```

The answer is `201 Created` with the member. Sending the same request again answers `409 Conflict`, as `application/problem+json`:

```json from=examples/src/test/java/io/github/af2b/result/examples/members/MembersApiTest.java
{
  "detail": "M-001 is already enrolled",
  "status": 409,
  "title": "Conflict"
}
```

A request with three mistakes hears about all of them at once:

```json from=examples/src/test/java/io/github/af2b/result/examples/members/MembersApiTest.java
{"plan": "GOLD", "startsOn": "soon"}
```

```json from=examples/src/test/java/io/github/af2b/result/examples/members/MembersApiTest.java
{
  "detail": "Invalid enrollment",
  "status": 400,
  "title": "Bad Request",
  "violations": ["id is required", "no plan GOLD", "soon is not a date"]
}
```

A Spring client reads these answers back as results: see [HTTP clients](http-clients.md).

## Asynchronous controllers and ResponseEntity

A method may also return a `CompletableFuture` of a result and, with WebFlux, a `Mono` of one. Inside a `ResponseEntity`, a success keeps the status and headers of the entity.

## Roll back on an error

Spring rolls a transaction back when a method throws, not when it returns an error. Add `result-spring-tx`, and a `@Transactional` method that returns an error rolls back too. `result-spring-boot` configures it.

The method must return the result itself. A `CompletableFuture` of a result runs after its transaction has ended, and a reactive transaction around a `Mono` of a result commits unless the `Mono` signals an exception: turn the error into one there, or use `ResultTransactions.execute` in a blocking step. A Kotlin `suspend` function is the same case: Spring runs it in a reactive transaction and the advisor never sees its result, so an error it returns commits unless the function throws it.

Without annotations, `ResultTransactions.execute(transactions, () -> step())` runs one step in a transaction that an error rolls back.

## Results inside a body

Add `result-jackson3` when a result is a field of a body, not the whole answer. Spring Boot picks up its module, and the field is written as `{"ok": value}` or `{"err": error}`. See [JSON](json.md).

## OpenAPI

With springdoc on the class path, the document describes the value of a success. An endpoint that returns `Result<Member, MemberError>` answers a `Member`, and one that returns `Result<Unit, MemberError>` answers `204` with no body. Error responses are not documented for you.

## Tests

`@WebMvcTest`, `@WebFluxTest` and `@JsonTest` apply the same configuration, so a controller answers in a slice as it does in the application.

## Without Spring Boot

Declare the advice yourself. For Spring MVC:

```java
@Bean
static ResultResponseAdvice resultResponseAdvice() {
  return new ResultResponseAdvice(
      error ->
          error instanceof MissingOrder(var id)
              ? ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No order " + id)
              : ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR));
}
```

For WebFlux, declare a `ResultResponseHandler`. For transactions, declare the advisor as an infrastructure bean, which `@EnableTransactionManagement` applies:

```java
@Bean
@Role(BeanDefinition.ROLE_INFRASTRUCTURE)
static ResultRollbackAdvisor resultRollbackAdvisor(
    TransactionAttributeSource attributes) {
  return new ResultRollbackAdvisor(attributes);
}
```

The advice must be a bean of the application context. In a standalone `MockMvc`, it rewrites the body only after Spring has picked a converter for the result.
