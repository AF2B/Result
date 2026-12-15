# Jakarta REST

`result-jaxrs` lets a resource method return a `Result` on any Jakarta REST 4 server, such as Jersey, RESTEasy or Quarkus.

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result-jaxrs</artifactId>
  <version>8</version>
</dependency>
```

Register `ResultResponseFilter` as a provider, with an `ErrorMapper` that says how each error answers:

```java
sealed interface MemberError {}
record NotFound(String id) implements MemberError {}
record AlreadyEnrolled(String id) implements MemberError {}

static Response answer(MemberError error) {
  return switch (error) {
    case NotFound(var id) ->
        Problem.response(Response.Status.NOT_FOUND, "No member " + id);
    case AlreadyEnrolled(var id) ->
        Problem.response(Response.Status.CONFLICT, id + " is already enrolled");
  };
}
```

| The method returns | The client gets |
|---|---|
| a success | the value, with the status and media type of the method |
| a success of `Unit` | `204 No Content` |
| an error | the `Response` of the `ErrorMapper` |

`Problem` is an RFC 9457 problem detail, written as `application/problem+json` by the JSON provider of the server. Without a mapper, a `WebApplicationException` answers its own response and any other error a bare `500`.
