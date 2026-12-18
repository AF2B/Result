# HTTP clients

A service that calls another one gets three kinds of answer: the value it asked for, an error the other service describes, or no answer at all. `result-http` reads all three from the HTTP client of the JDK as a result, and `result-spring` and `result-webflux` read the first two from the `RestClient` and the `WebClient` of Spring. The caller handles them in one `switch` instead of checking a status and catching exceptions.

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result-http</artifactId>
  <version>9</version>
</dependency>
```

`result-http` arrives in version 9. It needs nothing but the JDK.

## Read a response

`HttpResults.ofBody` builds a body handler from two others: one reads the body of a `2xx` response as the value, the other reads the body of any other response as the error. Here the member service answers JSON, and its errors are RFC 9457 problem details:

```java
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodySubscribers;
import java.util.concurrent.TimeUnit;

record Member(String id, String plan) {}
record Problem(int status, String detail) {}

sealed interface MemberError {}
record Refused(Problem problem) implements MemberError {}
record Unreachable(String reason) implements MemberError {}

static final JsonMapper JSON = JsonMapper.builder().build();

// Reads the JSON body as a value of the given type.
static <T> BodyHandler<T> json(Class<T> type) {
  return response ->
      BodySubscribers.mapping(
          BodySubscribers.ofByteArray(), body -> JSON.readValue(body, type));
}

static final BodyHandler<Result<Member, MemberError>> MEMBER =
    HttpResults.ofBody(
        json(Member.class),
        response ->
            BodySubscribers.mapping(
                json(Problem.class).apply(response), Refused::new));
```

`HttpClient.send` with this handler gives a `HttpResponse<Result<Member, MemberError>>`. The status and the headers stay on the response; the body is the result.

A side that does not matter, such as the body of a `204 No Content`, is read with `BodyHandlers.replacing(Unit.INSTANCE)`. A handler that reads `null`, such as `BodyHandlers.discarding()`, fails the response, because a result never holds `null`.

## Send a request

`HttpResults.send` sends the request and waits. A request that gets no response, because the connection failed or timed out, becomes an `IOException` error instead of an exception, so it joins the errors of the service:

```java
static Result<Member, MemberError> member(HttpClient client, URI members, String id)
    throws InterruptedException {
  var request = HttpRequest.newBuilder(members.resolve(id)).build();
  return HttpResults.send(client, request, MEMBER)
      .mapErrorTo(MemberError.class, failed -> new Unreachable(failed.toString()))
      .flatMap(HttpResponse::body);
}

static String describe(Result<Member, MemberError> member) {
  return switch (member) {
    case Result.Ok(var found) -> found.id() + " is on " + found.plan();
    case Result.Err(Refused(var problem)) ->
        problem.status() + ": " + problem.detail();
    case Result.Err(Unreachable(var reason)) -> "try again later: " + reason;
  };
}
```

An interruption is not an error of the exchange: `send` lets `InterruptedException` propagate, and the thread keeps its interrupt flag.

## Decide what a success is

Some APIs answer an expected outcome with a status that is not `2xx`. `ofBody` takes a predicate on the status and headers for them. This one reads a `404 Not Found` as a success with no member:

```java
static final BodyHandler<Result<Optional<Member>, MemberError>> MAYBE_MEMBER =
    HttpResults.ofBody(
        response -> HttpResults.successful(response) || response.statusCode() == 404,
        response ->
            response.statusCode() == 404
                ? BodySubscribers.replacing(Optional.<Member>empty())
                : BodySubscribers.mapping(
                    json(Member.class).apply(response), Optional::of),
        response ->
            BodySubscribers.mapping(
                json(Problem.class).apply(response), Refused::new));
```

## Without waiting

`HttpResults.sendAsync` sends the request without waiting. Its future completes with the response, or with the `IOException` of a request that got no response, so the unreachable service stays an error as with `send`. [Asynchronous steps](asynchronous-steps.md) chains the results it carries:

```java
static CompletionStage<Result<Member, MemberError>> memberLater(
    HttpClient client, HttpRequest request) {
  return HttpResults.sendAsync(client, request, MEMBER)
      .orTimeout(5, TimeUnit.SECONDS)
      .thenApply(
          sent ->
              sent.mapErrorTo(MemberError.class, failed -> new Unreachable(failed.toString()))
                  .flatMap(HttpResponse::body));
}
```

Any other failure, such as the `TimeoutException` of `orTimeout`, still fails the future. Cancelling the future, or completing it early as `orTimeout` does, cancels the exchange, so a request nobody waits for any more does not hold a connection.

## Spring RestClient

`result-spring` reads the responses of a `RestClient` the same way. `ResultExchanges.toResult` reads the body of a `2xx` response with the converters of the client, and reads any other response as a problem detail. A `ProblemReader` turns the problem into your error: it is the inverse of the `ProblemMapper` that answers errors on the server side.

```java
import io.github.af2b.result.spring.ProblemReader;
import io.github.af2b.result.spring.ResultExchanges;
import org.springframework.web.client.RestClient;

static final ProblemReader<MemberError> REFUSED =
    problem ->
        new Refused(new Problem(problem.getStatus(), String.valueOf(problem.getDetail())));

static Result<Member, MemberError> memberWithSpring(RestClient members, String id) {
  return members
      .get()
      .uri("{id}", id)
      .exchange(ResultExchanges.toResult(Member.class, REFUSED));
}
```

A body that is not JSON, JSON that is not an object such as the truncated answer of a proxy, or no body gives the bare problem of the status, so a `503` from a proxy still becomes an error. A value of type `Unit` ignores the body, for a `204 No Content`. A request that gets no response still throws the `ResourceAccessException` of Spring; `Result.attempt(ResourceAccessException.class, ...)` makes it an error.

## Spring WebClient

`result-webflux` has the same `ProblemReader` and `ResultExchanges` for `exchangeToMono`:

```java from=result-webflux/src/test/java/io/github/af2b/result/webflux/snippets/ClientSnippetsTest.java
    ProblemReader<MemberError> errors = problem -> memberError(id, problem);
    Mono<Result<Member, MemberError>> member =
        members
            .get()
            .uri("/members/{id}", id)
            .exchangeToMono(ResultExchanges.toResult(Member.class, errors));
```

It reads the extension members of a problem detail, such as the `violations` that the [Spring Boot guide](spring-boot.md) adds, into its properties.

## Try it

This stand-in for the member service answers one member and one problem detail. The HTTP client of the JDK and the `RestClient` of Spring read them, and then the JDK client finds no server:

```java
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

static void answer(HttpExchange exchange, int status, String json) throws IOException {
  byte[] body = json.getBytes(StandardCharsets.UTF_8);
  exchange.getResponseHeaders().add("Content-Type", "application/json");
  exchange.sendResponseHeaders(status, body.length);
  try (var out = exchange.getResponseBody()) {
    out.write(body);
  }
}

public static void main(String[] args) throws Exception {
  var server =
      HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
  server.createContext(
      "/members/M-001",
      exchange -> answer(exchange, 200, """
          {"id": "M-001", "plan": "BASIC"}"""));
  server.createContext(
      "/members/M-999",
      exchange -> answer(exchange, 404, """
          {"title": "Not Found", "status": 404, "detail": "No member M-999"}"""));
  server.start();
  var members =
      URI.create("http://localhost:" + server.getAddress().getPort() + "/members/");

  try (var client = HttpClient.newHttpClient()) {
    System.out.println(describe(member(client, members, "M-001")));
    System.out.println(describe(member(client, members, "M-999")));

    var spring = RestClient.create(members.toString());
    System.out.println(describe(memberWithSpring(spring, "M-001")));
    System.out.println(describe(memberWithSpring(spring, "M-999")));

    server.stop(0);
    var answered = describe(member(client, members, "M-001"));
    System.out.println(answered.substring(0, answered.indexOf(':')));
  }
}
```

```text output
M-001 is on BASIC
404: No member M-999
M-001 is on BASIC
404: No member M-999
try again later
```
