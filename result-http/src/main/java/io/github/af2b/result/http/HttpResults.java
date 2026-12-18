package io.github.af2b.result.http;

import io.github.af2b.result.Result;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodySubscriber;
import java.net.http.HttpResponse.BodySubscribers;
import java.net.http.HttpResponse.ResponseInfo;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * Reads the responses of {@link HttpClient} as results. A body handler reads the body of a
 * successful response as the value, and the body of any other response as the error:
 *
 * {@snippet class=io.github.af2b.result.http.snippets.HttpSnippetsTest region=read}
 *
 * <p>Each side is read by a body handler of the JDK, or by one that reads JSON. A handler whose
 * body is {@code null}, such as {@link HttpResponse.BodyHandlers#discarding()}, cannot be the value
 * or the error of a result: {@link HttpResponse.BodyHandlers#replacing(Object)
 * BodyHandlers.replacing(Unit.INSTANCE)} reads a body that does not matter.
 *
 * @since 9
 */
public final class HttpResults {

  private static final int FIRST_SUCCESS = 200;
  private static final int FIRST_REDIRECTION = 300;

  private HttpResults() {}

  /**
   * Tells whether the status of a response is a success, from {@code 200} to {@code 299}.
   *
   * @param response the status and the headers of the response
   * @return {@code true} for a {@code 2xx} status
   */
  public static boolean successful(ResponseInfo response) {
    int status = response.statusCode();
    return status >= FIRST_SUCCESS && status < FIRST_REDIRECTION;
  }

  /**
   * Reads the body of a {@code 2xx} response as the value and the body of any other response as the
   * error.
   *
   * @param success reads the body of a successful response
   * @param failure reads the body of any other response; it receives the status too
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the body handler
   */
  public static <T, E> BodyHandler<Result<T, E>> ofBody(
      BodyHandler<? extends T> success, BodyHandler<? extends E> failure) {
    return ofBody(HttpResults::successful, success, failure);
  }

  /**
   * Reads the body of a response as the value when a predicate accepts its status and headers, and
   * as the error otherwise: for an API that answers {@code 404 Not Found} as an expected outcome,
   * for instance.
   *
   * @param succeeded tells whether a response is a success
   * @param success reads the body of a successful response
   * @param failure reads the body of any other response
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the body handler; its body fails with a {@link NullPointerException} when the chosen
   *     handler reads {@code null}
   */
  public static <T, E> BodyHandler<Result<T, E>> ofBody(
      Predicate<? super ResponseInfo> succeeded,
      BodyHandler<? extends T> success,
      BodyHandler<? extends E> failure) {
    Objects.requireNonNull(succeeded, "succeeded");
    Objects.requireNonNull(success, "success");
    Objects.requireNonNull(failure, "failure");
    return response ->
        succeeded.test(response)
            ? mapped(success.apply(response), Result::<T, E>ok)
            : mapped(failure.apply(response), Result::<T, E>err);
  }

  /**
   * Sends a request and waits for the response. A request that does not get a response, because the
   * connection failed or timed out, becomes an error instead of an exception:
   *
   * {@snippet class=io.github.af2b.result.http.snippets.HttpSnippetsTest region=send}
   *
   * @param client the client
   * @param request the request
   * @param handler reads the body, such as {@link #ofBody}
   * @param <T> type of the body
   * @return the response, or the {@link IOException} that ended the exchange
   * @throws InterruptedException if the thread is interrupted while it waits; it is not an error of
   *     the exchange, so it propagates
   */
  public static <T> Result<HttpResponse<T>, IOException> send(
      HttpClient client, HttpRequest request, BodyHandler<T> handler) throws InterruptedException {
    Objects.requireNonNull(client, "client");
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(handler, "handler");
    HttpResponse<T> response;
    try {
      response = client.send(request, handler);
    } catch (IOException failed) {
      return Result.err(failed);
    }
    return Result.ok(response);
  }

  /**
   * Sends a request without waiting for the response. A request that does not get a response,
   * because the connection failed or timed out, completes the future with an error instead of
   * failing it:
   *
   * {@snippet class=io.github.af2b.result.http.snippets.HttpSnippetsTest region=sendAsync}
   *
   * @param client the client
   * @param request the request
   * @param handler reads the body, such as {@link #ofBody}
   * @param <T> type of the body
   * @return a future that completes with the response, or with the {@link IOException} that ended
   *     the exchange; it fails with any other exception. Cancelling it, or completing it early, as
   *     {@code orTimeout} does, cancels the exchange
   * @since 9
   */
  // The callback only cancels the exchange, whose outcome the answer already carries; cancelling
  // an exchange that is done does nothing.
  @SuppressWarnings("FutureReturnValueIgnored")
  public static <T> CompletableFuture<Result<HttpResponse<T>, IOException>> sendAsync(
      HttpClient client, HttpRequest request, BodyHandler<T> handler) {
    Objects.requireNonNull(client, "client");
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(handler, "handler");
    CompletableFuture<HttpResponse<T>> exchange = client.sendAsync(request, handler);
    CompletableFuture<Result<HttpResponse<T>, IOException>> answer =
        exchange.handle(HttpResults::settled);
    answer.whenComplete((result, failure) -> exchange.cancel(true));
    return answer;
  }

  // Turns the outcome of an exchange into a result: only an IOException is an error of the
  // exchange, any other failure keeps failing the future.
  private static <T> Result<HttpResponse<T>, IOException> settled(
      @Nullable HttpResponse<T> response, @Nullable Throwable failure) {
    if (failure == null) {
      return Result.ok(Objects.requireNonNull(response, "response"));
    }
    Throwable cause = failure instanceof CompletionException ? failure.getCause() : failure;
    if (cause instanceof IOException failed) {
      return Result.err(failed);
    }
    throw failure instanceof CompletionException completion
        ? completion
        : new CompletionException(failure);
  }

  private static <B, R> BodySubscriber<R> mapped(
      BodySubscriber<B> body, Function<? super B, R> wrap) {
    return BodySubscribers.mapping(Objects.requireNonNull(body, "body subscriber"), wrap);
  }
}
