package io.github.af2b.result.http;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpResponse.ResponseInfo;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpResultsTest {

  private static final int NO_BODY = -1;
  private static final String MEMBER = "M-001 BASIC";
  private static final String MISSING = "no member M-999";

  private record Status(int statusCode) implements ResponseInfo {
    @Override
    public HttpHeaders headers() {
      return HttpHeaders.of(Map.of(), (name, value) -> true);
    }

    @Override
    public HttpClient.Version version() {
      return HttpClient.Version.HTTP_1_1;
    }
  }

  private HttpServer server;
  private HttpClient client;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    answer("/members/M-001", 200, MEMBER);
    answer("/members/M-999", 404, MISSING);
    answer("/members/M-002", 204, "");
    server.start();
    client = HttpClient.newHttpClient();
  }

  @AfterEach
  void stop() {
    client.close();
    server.stop(0);
  }

  private void answer(String path, int status, String body) {
    server.createContext(
        path,
        exchange -> {
          byte[] bytes = body.getBytes(UTF_8);
          exchange.sendResponseHeaders(status, bytes.length == 0 ? NO_BODY : bytes.length);
          try (var out = exchange.getResponseBody()) {
            out.write(bytes);
          }
        });
  }

  private HttpRequest get(String path) {
    var address = server.getAddress();
    return HttpRequest.newBuilder(
            URI.create("http://" + address.getHostString() + ":" + address.getPort() + path))
        .build();
  }

  private <T> HttpResponse<T> send(String path, BodyHandler<T> handler)
      throws IOException, InterruptedException {
    return client.send(get(path), handler);
  }

  private static BodyHandler<Result<String, String>> strings() {
    return HttpResults.ofBody(BodyHandlers.ofString(), BodyHandlers.ofString());
  }

  @Test
  void aSuccessIsATwoHundredStatus() {
    assertFalse(HttpResults.successful(new Status(199)));
    assertTrue(HttpResults.successful(new Status(200)));
    assertTrue(HttpResults.successful(new Status(299)));
    assertFalse(HttpResults.successful(new Status(300)));
    assertFalse(HttpResults.successful(new Status(404)));
  }

  @Test
  void readsTheBodyOfASuccessAsTheValue() throws Exception {
    var response = send("/members/M-001", strings());
    assertEquals(Result.ok(MEMBER), response.body());
    assertEquals(200, response.statusCode());
  }

  @Test
  void readsTheBodyOfAFailureAsTheError() throws Exception {
    var response = send("/members/M-999", strings());
    assertEquals(Result.err(MISSING), response.body());
  }

  @Test
  void theFailureHandlerSeesTheStatus() throws Exception {
    BodyHandler<Result<String, Integer>> handler =
        HttpResults.ofBody(
            BodyHandlers.ofString(),
            response -> HttpResponse.BodySubscribers.replacing(response.statusCode()));
    assertEquals(Result.err(404), send("/members/M-999", handler).body());
  }

  @Test
  void aPredicateDecidesWhatASuccessIs() throws Exception {
    BodyHandler<Result<String, String>> handler =
        HttpResults.ofBody(
            response -> response.statusCode() != 500,
            BodyHandlers.ofString(),
            BodyHandlers.ofString());
    assertEquals(Result.ok(MISSING), send("/members/M-999", handler).body());
  }

  @Test
  void readsABodyThatDoesNotMatterAsUnit() throws Exception {
    BodyHandler<Result<Unit, String>> handler =
        HttpResults.ofBody(BodyHandlers.replacing(Unit.INSTANCE), BodyHandlers.ofString());
    assertEquals(Result.ok(), send("/members/M-002", handler).body());
  }

  @Test
  void aNullBodyFailsTheResponse() {
    BodyHandler<Result<Void, String>> handler =
        HttpResults.ofBody(BodyHandlers.discarding(), BodyHandlers.ofString());
    var failed = assertThrows(IOException.class, () -> send("/members/M-002", handler));
    assertInstanceOf(NullPointerException.class, failed.getCause());
  }

  @Test
  void aHandlerWithoutASubscriberFailsTheResponse() {
    BodyHandler<Result<String, String>> handler =
        HttpResults.ofBody(BodyHandlers.ofString(), response -> null);
    var failed = assertThrows(IOException.class, () -> send("/members/M-999", handler));
    assertInstanceOf(NullPointerException.class, failed.getCause());
  }

  @Test
  void sendsAndKeepsTheResponse() throws Exception {
    switch (HttpResults.send(client, get("/members/M-001"), strings())) {
      case Result.Ok<HttpResponse<Result<String, String>>, IOException>(var response) ->
          assertEquals(Result.ok(MEMBER), response.body());
      case Result.Err<HttpResponse<Result<String, String>>, IOException>(var failed) ->
          throw new AssertionError(failed);
    }
  }

  @Test
  void aRequestWithoutAResponseIsAnError() throws Exception {
    var request = get("/members/M-001");
    server.stop(0);
    switch (HttpResults.send(client, request, strings())) {
      case Result.Ok<?, IOException>(var response) -> throw new AssertionError(response);
      case Result.Err<?, IOException>(var failed) ->
          assertInstanceOf(ConnectException.class, failed);
    }
  }

  @Test
  void anInterruptionPropagates() {
    Thread.currentThread().interrupt();
    try {
      assertThrows(
          InterruptedException.class,
          () -> HttpResults.send(client, get("/members/M-001"), strings()));
    } finally {
      Thread.interrupted();
    }
  }

  @Test
  void rejectsMissingArguments() {
    BodyHandler<String> text = BodyHandlers.ofString();
    var request = get("/members/M-001");
    assertThrows(NullPointerException.class, () -> HttpResults.ofBody(null, text, text));
    assertThrows(
        NullPointerException.class, () -> HttpResults.ofBody(response -> true, null, text));
    assertThrows(
        NullPointerException.class, () -> HttpResults.ofBody(response -> true, text, null));
    assertThrows(NullPointerException.class, () -> HttpResults.send(null, request, text));
    assertThrows(NullPointerException.class, () -> HttpResults.send(client, null, text));
    assertThrows(NullPointerException.class, () -> HttpResults.send(client, request, null));
  }

  @Test
  void theSameHandlerServesManyResponses() throws Exception {
    var handler = strings();
    assertEquals(Result.ok(MEMBER), send("/members/M-001", handler).body());
    assertEquals(Result.err(MISSING), send("/members/M-999", handler).body());
  }
}
