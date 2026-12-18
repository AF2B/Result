package io.github.af2b.result.webflux;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.lang.reflect.Type;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.codec.DecodingException;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * Reads the responses of a {@link WebClient} as results, for {@link
 * WebClient.RequestHeadersSpec#exchangeToMono(Function) exchangeToMono}:
 *
 * {@snippet class=io.github.af2b.result.webflux.snippets.ClientSnippetsTest region=exchange}
 *
 * <p>The body of a {@code 2xx} response is read as the value, with the codecs of the client; a
 * value of type {@link Unit} ignores the body, for a {@code 204 No Content}. Any other response
 * becomes an error: its body is read as a problem detail when it is JSON, and a body that is not,
 * or none, gives the bare problem detail of the status. The {@link ProblemReader} turns the problem
 * into the error.
 *
 * @since 9
 */
public final class ResultExchanges {

  private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT =
      new ParameterizedTypeReference<>() {};

  private ResultExchanges() {}

  /**
   * Reads the value as a class.
   *
   * @param valueType the class of the value
   * @param reader reads the error of a failed response
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the exchange function; its result fails with {@link IllegalStateException} when a
   *     success that is not {@link Unit} has no body
   */
  public static <T, E> Function<ClientResponse, Mono<Result<T, E>>> toResult(
      Class<T> valueType, ProblemReader<? extends E> reader) {
    Objects.requireNonNull(valueType, "valueType");
    Objects.requireNonNull(reader, "reader");
    return response -> read(response, valueType, reader, response.bodyToMono(valueType));
  }

  /**
   * Reads the value as a generic type, such as a list.
   *
   * @param valueType the type of the value
   * @param reader reads the error of a failed response
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the exchange function; its result fails with {@link IllegalStateException} when a
   *     success that is not {@link Unit} has no body
   */
  public static <T, E> Function<ClientResponse, Mono<Result<T, E>>> toResult(
      ParameterizedTypeReference<T> valueType, ProblemReader<? extends E> reader) {
    Objects.requireNonNull(valueType, "valueType");
    Objects.requireNonNull(reader, "reader");
    return response -> read(response, valueType.getType(), reader, response.bodyToMono(valueType));
  }

  // The body is read only by the Mono that the chosen case subscribes to.
  private static <T, E> Mono<Result<T, E>> read(
      ClientResponse response, Type valueType, ProblemReader<? extends E> reader, Mono<T> body) {
    HttpStatusCode status = response.statusCode();
    if (!status.is2xxSuccessful()) {
      return problem(response, status)
          .map(problem -> Result.err(Objects.requireNonNull(reader.toError(problem), "error")));
    }
    if (valueType == Unit.class) {
      @SuppressWarnings("unchecked") // T is Unit.
      T unit = (T) Unit.INSTANCE;
      return response.releaseBody().thenReturn(Result.ok(unit));
    }
    return body.map(Result::<T, E>ok)
        .switchIfEmpty(
            Mono.error(() ->
                new IllegalStateException(
                    "A " + status + " response has no body: read its value as Unit.")));
  }

  private static Mono<ProblemDetail> problem(ClientResponse response, HttpStatusCode status) {
    Mono<ProblemDetail> read =
        response.headers().contentType().filter(Problems::isJson).isPresent()
            ? response
                .bodyToMono(JSON_OBJECT)
                .map(members -> Problems.fromJson(members, status))
                // A body that is not a JSON object, such as the truncated answer of a proxy, still
                // has the status that tells the error.
                .onErrorResume(DecodingException.class, unreadable -> Mono.empty())
            : response.releaseBody().then(Mono.empty());
    return read.defaultIfEmpty(ProblemDetail.forStatus(status));
  }
}
