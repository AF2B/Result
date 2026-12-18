package io.github.af2b.result.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import io.github.af2b.result.Result;
import java.io.IOException;
import java.net.Authenticator;
import java.net.ConnectException;
import java.net.CookieHandler;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SendAsyncTest {

  private static final String MEMBER = "M-001 BASIC";
  private static final BodyHandler<String> TEXT = BodyHandlers.ofString();

  // A client whose exchange is the future that a test gives it.
  private static final class Scripted extends HttpClient {
    private final CompletableFuture<?> exchange;

    Scripted(CompletableFuture<?> exchange) {
      this.exchange = exchange;
    }

    @Override
    public Optional<CookieHandler> cookieHandler() {
      return Optional.empty();
    }

    @Override
    public Optional<Duration> connectTimeout() {
      return Optional.empty();
    }

    @Override
    public Redirect followRedirects() {
      return Redirect.NEVER;
    }

    @Override
    public Optional<ProxySelector> proxy() {
      return Optional.empty();
    }

    @Override
    public SSLContext sslContext() {
      throw new UnsupportedOperationException();
    }

    @Override
    public SSLParameters sslParameters() {
      throw new UnsupportedOperationException();
    }

    @Override
    public Optional<Authenticator> authenticator() {
      return Optional.empty();
    }

    @Override
    public Version version() {
      return Version.HTTP_1_1;
    }

    @Override
    public Optional<Executor> executor() {
      return Optional.empty();
    }

    @Override
    public <T> HttpResponse<T> send(HttpRequest request, BodyHandler<T> handler) {
      throw new UnsupportedOperationException();
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(
        HttpRequest request, BodyHandler<T> handler) {
      return (CompletableFuture<HttpResponse<T>>) exchange;
    }

    @Override
    public <T> CompletableFuture<HttpResponse<T>> sendAsync(
        HttpRequest request, BodyHandler<T> handler, HttpResponse.PushPromiseHandler<T> pushes) {
      return sendAsync(request, handler);
    }
  }

  private HttpServer server;
  private HttpClient client;
  private HttpRequest request;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/members/M-001",
        exchange -> {
          byte[] body = MEMBER.getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(200, body.length);
          try (var out = exchange.getResponseBody()) {
            out.write(body);
          }
        });
    server.start();
    client = HttpClient.newHttpClient();
    var address = server.getAddress();
    request =
        HttpRequest.newBuilder(
                URI.create(
                    "http://"
                        + address.getHostString()
                        + ":"
                        + address.getPort()
                        + "/members/M-001"))
            .build();
  }

  @AfterEach
  void stop() {
    client.close();
    server.stop(0);
  }

  private static Throwable failureOf(CompletableFuture<?> answer) {
    return assertThrows(CompletionException.class, answer::join).getCause();
  }

  @Test
  void completesWithTheResponse() {
    switch (HttpResults.sendAsync(client, request, TEXT).join()) {
      case Result.Ok<HttpResponse<String>, IOException>(var response) -> {
        assertEquals(MEMBER, response.body());
        assertEquals(200, response.statusCode());
      }
      case Result.Err<HttpResponse<String>, IOException>(var failed) ->
          throw new AssertionError(failed);
    }
  }

  @Test
  void aRequestWithoutAResponseCompletesWithAnError() {
    server.stop(0);
    switch (HttpResults.sendAsync(client, request, TEXT).join()) {
      case Result.Ok<?, IOException>(var response) -> throw new AssertionError(response);
      case Result.Err<?, IOException>(var failed) ->
          assertInstanceOf(ConnectException.class, failed);
    }
  }

  @Test
  void anExchangeThatFailsWithAnIOExceptionIsAnError() {
    var failed = new IOException("reset");
    var direct = new Scripted(CompletableFuture.failedFuture(failed));
    assertEquals(Result.err(failed), HttpResults.sendAsync(direct, request, TEXT).join());
    var wrapped = new Scripted(CompletableFuture.failedFuture(failed).thenApply(body -> body));
    assertEquals(Result.err(failed), HttpResults.sendAsync(wrapped, request, TEXT).join());
  }

  @Test
  void anyOtherFailureFailsTheFuture() {
    var broken = new IllegalStateException("broken");
    var direct = new Scripted(CompletableFuture.failedFuture(broken));
    assertSame(broken, failureOf(HttpResults.sendAsync(direct, request, TEXT)));
    var wrapped = new Scripted(CompletableFuture.failedFuture(broken).thenApply(body -> body));
    assertSame(broken, failureOf(HttpResults.sendAsync(wrapped, request, TEXT)));
  }

  @Test
  void aCompletionWithoutACauseFailsTheFuture() {
    var empty = new CompletionException(null);
    var scripted = new Scripted(CompletableFuture.failedFuture(empty));
    var answer = HttpResults.sendAsync(scripted, request, TEXT);
    assertSame(empty, assertThrows(CompletionException.class, answer::join));
  }

  @Test
  void cancellingTheFutureCancelsTheExchange() {
    var exchange = new CompletableFuture<HttpResponse<String>>();
    var answer = HttpResults.sendAsync(new Scripted(exchange), request, TEXT);
    assertTrue(answer.cancel(true));
    assertTrue(exchange.isCancelled());
  }

  @Test
  void aTimeoutCancelsTheExchange() {
    var exchange = new CompletableFuture<HttpResponse<String>>();
    var answer =
        HttpResults.sendAsync(new Scripted(exchange), request, TEXT)
            .orTimeout(1, TimeUnit.MILLISECONDS);
    assertInstanceOf(TimeoutException.class, failureOf(answer));
    // The timer thread cancels the exchange after it completes the answer, so the test may wake up
    // first: nothing else completes the exchange, so waiting for it waits for the cancellation.
    assertThrows(CancellationException.class, exchange::join);
    assertTrue(exchange.isCancelled());
  }

  @Test
  void aCompletedExchangeStaysCompleted() {
    var exchange = new CompletableFuture<HttpResponse<String>>();
    var answer = HttpResults.sendAsync(new Scripted(exchange), request, TEXT);
    var failed = new IOException("reset");
    exchange.completeExceptionally(failed);
    assertEquals(Result.err(failed), answer.join());
    assertFalse(exchange.isCancelled());
  }

  @Test
  void rejectsMissingArguments() {
    assertThrows(NullPointerException.class, () -> HttpResults.sendAsync(null, request, TEXT));
    assertThrows(NullPointerException.class, () -> HttpResults.sendAsync(client, null, TEXT));
    assertThrows(NullPointerException.class, () -> HttpResults.sendAsync(client, request, null));
  }
}
