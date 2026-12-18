# Javalin

`result-javalin` lets a Javalin 7 handler return a `Result`: the value answers as JSON, and the error as an RFC 9457 problem detail.

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result-javalin</artifactId>
  <version>9</version>
</dependency>
```

## Answer with a result

Map each error to a `Problem` once, with a `switch` that the compiler keeps exhaustive:

```java
import io.github.af2b.result.Unit;
import io.github.af2b.result.javalin.ErrorMapper;
import io.github.af2b.result.javalin.JavalinResults;
import io.github.af2b.result.javalin.Problem;
import io.javalin.Javalin;
import io.javalin.config.JavalinConfig;
import io.javalin.http.HttpStatus;
import java.net.URI;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

record Member(String id, String plan) {}

sealed interface MemberError {}
record NotFound(String id) implements MemberError {}
record AlreadyEnrolled(String id) implements MemberError {}

static final ErrorMapper<MemberError> ERRORS =
    error ->
        switch (error) {
          case NotFound(var id) -> Problem.of(HttpStatus.NOT_FOUND, "No member " + id);
          case AlreadyEnrolled(var id) ->
              Problem.of(HttpStatus.CONFLICT, id + " is already enrolled");
        };
```

Then wrap each handler that returns a result:

```java
static Result<Member, MemberError> find(String id) {
  return "M-001".equals(id)
      ? Result.ok(new Member(id, "BASIC"))
      : Result.err(new NotFound(id));
}

static Result<Unit, MemberError> cancel(String id) {
  return find(id).map(member -> Unit.INSTANCE);
}

static Javalin members() {
  return Javalin.create(
      config -> {
        config.routes.get(
            "/members/{id}",
            JavalinResults.handler(context -> find(context.pathParam("id")), ERRORS));
        config.routes.delete(
            "/members/{id}",
            JavalinResults.handler(context -> cancel(context.pathParam("id")), ERRORS));
      });
}
```

| The handler returns | The client gets |
|---|---|
| a success | the value as JSON, with the status the handler set, `200 OK` by default |
| a success of `Unit` | `204 No Content` |
| an error | the `Problem` of the `ErrorMapper`, as `application/problem+json` with its status |

`GET /members/M-999` answers:

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "No member M-999"
}
```

The JSON comes from the JSON mapper of Javalin: Jackson 2 when it is on the class path, or Jackson 3 with `config.jsonMapper(new JavalinJackson3())` from Javalin 7.2.

The mapper writes the value by its class, because a handler does not declare the type of its value. The elements of a `List<Pet>` whose `Pet` has `@JsonTypeInfo` lose their type ids: answer a record that holds the list, such as `record Pets(List<Pet> pets)`, and Jackson writes each element with its id.

An exception that the handler throws is not an error of the result: it goes to the exception handlers of Javalin, as before.

## Say more about a problem

A problem without a detail leaves the member out. `withType` names a kind of problem that the status does not describe alone, `withInstance` names this occurrence, and `withProperty` adds an extension member, such as the fields that failed a validation. The extension members follow the standard ones in the order they were added:

```java
record InvalidMember(String id, List<String> fields) {}

static Problem invalid(InvalidMember invalid) {
  return Problem.of(HttpStatus.UNPROCESSABLE_CONTENT, "The member is not valid")
      .withType(URI.create("https://members.example/problems/invalid"))
      .withInstance(URI.create("/members/" + invalid.id()))
      .withProperty("fields", invalid.fields());
}
```

```json
{
  "type": "https://members.example/problems/invalid",
  "title": "Unprocessable Content",
  "status": 422,
  "detail": "The member is not valid",
  "instance": "/members/M-003",
  "fields": ["plan", "birthDate"]
}
```

An extension member cannot take the name of a standard one, and its value is written by the JSON mapper of Javalin.

## Set the status of a success

The handler gets the `Context`, so it can set the status of a success, such as `201 Created`. An error always answers with the status of its problem. Register the route in the `config` of `Javalin.create`:

```java
static Result<Member, MemberError> enroll(String id) {
  return Result.ok(new Member(id, "BASIC"));
}

static void enrollRoute(JavalinConfig config) {
  config.routes.post(
      "/members/{id}",
      JavalinResults.handler(
          context -> {
            context.status(HttpStatus.CREATED);
            return enroll(context.pathParam("id"));
          },
          ERRORS));
}
```

## Results that come later

`JavalinResults.async` takes a handler that returns a `CompletionStage` of a result, such as a call to another service. Javalin answers when the stage completes, without holding a thread meanwhile:

```java
static CompletionStage<Result<Member, MemberError>> findLater(String id) {
  return CompletableFuture.supplyAsync(() -> find(id));
}

static void asyncRoute(JavalinConfig config) {
  config.routes.get(
      "/later/{id}",
      JavalinResults.async(context -> findLater(context.pathParam("id")), ERRORS));
}
```

A stage that fails goes to the exception handlers of Javalin.

## Without a handler of its own

`JavalinResults.answer(context, result, errors)` writes a result from any handler, for a route that does more than return it.

`ErrorMapper.httpResponseExceptions()` maps the errors that are already an `HttpResponseException` of Javalin, such as a `BadRequestResponse`, by their status and message. Any other error answers a bare `500` that shows nothing internal: map your own errors with a mapper of your own.
