package io.github.af2b.result.http.snippets;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.net.httpserver.HttpServer;
import io.github.af2b.result.Result;
import io.github.af2b.result.http.HttpResults;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpResponse.BodySubscribers;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class HttpSnippetsTest {

  sealed interface MemberError {
    record NotFound(String detail) implements MemberError {}

    record Unreachable(String reason) implements MemberError {}
  }

  private HttpServer server;
  private final HttpClient client = HttpClient.newHttpClient();

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/members/M-999",
        exchange -> {
          byte[] body = "no member M-999".getBytes(UTF_8);
          exchange.sendResponseHeaders(404, body.length);
          try (var out = exchange.getResponseBody()) {
            out.write(body);
          }
        });
    server.start();
  }

  @AfterEach
  void stop() {
    client.close();
    server.stop(0);
  }

  private URI members() {
    var address = server.getAddress();
    return URI.create("http://" + address.getHostString() + ":" + address.getPort() + "/members/");
  }

  @Test
  void read() throws Exception {
    URI members = members();
    // @start region="read"
    BodyHandler<Result<String, MemberError>> member =
        HttpResults.ofBody(
            BodyHandlers.ofString(),
            response ->
                BodySubscribers.mapping(
                    BodySubscribers.ofString(UTF_8), MemberError.NotFound::new));
    HttpResponse<Result<String, MemberError>> response =
        client.send(HttpRequest.newBuilder(members.resolve("M-999")).build(), member);
    // response.body() is Err[NotFound[detail=no member M-999]]
    // @end
    assertEquals(Result.err(new MemberError.NotFound("no member M-999")), response.body());
  }

  @Test
  void send() throws Exception {
    URI members = members();
    BodyHandler<Result<String, MemberError>> member =
        HttpResults.ofBody(
            BodyHandlers.ofString(),
            response ->
                BodySubscribers.mapping(
                    BodySubscribers.ofString(UTF_8), MemberError.NotFound::new));
    server.stop(0);
    // @start region="send"
    Result<String, MemberError> found =
        HttpResults.send(client, HttpRequest.newBuilder(members.resolve("M-001")).build(), member)
            .mapErrorTo(MemberError.class, failed -> new MemberError.Unreachable(failed.toString()))
            .flatMap(HttpResponse::body);
    // found is Err[Unreachable[...]] when the server does not answer
    // @end
    assertEquals(MemberError.Unreachable.class, found.fold(Object::getClass, Object::getClass));
  }

  @Test
  void sendAsync() {
    URI members = members();
    BodyHandler<Result<String, MemberError>> member =
        HttpResults.ofBody(
            BodyHandlers.ofString(),
            response ->
                BodySubscribers.mapping(
                    BodySubscribers.ofString(UTF_8), MemberError.NotFound::new));
    // @start region="sendAsync"
    CompletionStage<Result<String, MemberError>> found =
        HttpResults.sendAsync(
                client, HttpRequest.newBuilder(members.resolve("M-999")).build(), member)
            .orTimeout(5, TimeUnit.SECONDS)
            .thenApply(sent ->
                sent.mapErrorTo(
                        MemberError.class, failed -> new MemberError.Unreachable(failed.toString()))
                    .flatMap(HttpResponse::body));
    // found completes with Err[NotFound[detail=no member M-999]]
    // @end
    assertEquals(
        Result.err(new MemberError.NotFound("no member M-999")),
        found.toCompletableFuture().join());
  }
}
