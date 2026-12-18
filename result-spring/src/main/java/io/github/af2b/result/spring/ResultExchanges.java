package io.github.af2b.result.spring;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse;
import org.springframework.web.client.RestClient.RequestHeadersSpec.ExchangeFunction;
import org.springframework.web.client.RestClientException;

/**
 * Reads the responses of a {@link RestClient} as results, for {@link
 * RestClient.RequestHeadersSpec#exchange(ExchangeFunction) exchange}:
 *
 * {@snippet class=io.github.af2b.result.spring.snippets.ClientSnippetsTest region=exchange}
 *
 * <p>The body of a {@code 2xx} response is read as the value, with the message converters of the
 * client; a value of type {@link Unit} ignores the body, for a {@code 204 No Content}. Any other
 * response becomes an error: its body is read as a problem detail when it is JSON, and a body that
 * is not, or none, gives the bare problem detail of the status. The {@link ProblemReader} turns the
 * problem into the error.
 *
 * @since 9
 */
public final class ResultExchanges {

  private ResultExchanges() {}

  /**
   * Reads the value as a class.
   *
   * @param valueType the class of the value
   * @param reader reads the error of a failed response
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the exchange function; it throws {@link IllegalStateException} when a success that is
   *     not {@link Unit} has no body
   */
  public static <T, E> ExchangeFunction<Result<T, E>> toResult(
      Class<T> valueType, ProblemReader<? extends E> reader) {
    Objects.requireNonNull(valueType, "valueType");
    Objects.requireNonNull(reader, "reader");
    return (request, response) ->
        read(response, valueType, reader, () -> response.bodyTo(valueType));
  }

  /**
   * Reads the value as a generic type, such as a list.
   *
   * @param valueType the type of the value
   * @param reader reads the error of a failed response
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the exchange function; it throws {@link IllegalStateException} when a success that is
   *     not {@link Unit} has no body
   */
  public static <T, E> ExchangeFunction<Result<T, E>> toResult(
      ParameterizedTypeReference<T> valueType, ProblemReader<? extends E> reader) {
    Objects.requireNonNull(valueType, "valueType");
    Objects.requireNonNull(reader, "reader");
    return (request, response) ->
        read(response, valueType.getType(), reader, () -> response.bodyTo(valueType));
  }

  @FunctionalInterface
  private interface Body<T> {
    @Nullable T read() throws IOException;
  }

  private static <T, E> Result<T, E> read(
      ConvertibleClientHttpResponse response,
      Type valueType,
      ProblemReader<? extends E> reader,
      Body<T> body)
      throws IOException {
    HttpStatusCode status = response.getStatusCode();
    if (!status.is2xxSuccessful()) {
      return Result.err(Objects.requireNonNull(reader.toError(problem(response, status)), "error"));
    }
    if (valueType == Unit.class) {
      @SuppressWarnings("unchecked") // T is Unit.
      T unit = (T) Unit.INSTANCE;
      return Result.ok(unit);
    }
    T value = body.read();
    if (value == null) {
      throw new IllegalStateException(
          "A " + status + " response has no body: read its value as Unit.");
    }
    return Result.ok(value);
  }

  private static ProblemDetail problem(
      ConvertibleClientHttpResponse response, HttpStatusCode status) throws IOException {
    MediaType type = response.getHeaders().getContentType();
    ProblemDetail problem =
        type != null && Problems.isJson(type) ? readableProblem(response) : null;
    return Problems.withStatus(problem, status);
  }

  // The problem in a JSON body, or null when the body is not a JSON object, such as the truncated
  // answer of a proxy: the status still tells the error.
  private static @Nullable ProblemDetail readableProblem(ConvertibleClientHttpResponse response) {
    try {
      return response.bodyTo(ProblemDetail.class);
    } catch (RestClientException unreadable) {
      if (unreadable.getCause() instanceof HttpMessageNotReadableException) {
        return null;
      }
      throw unreadable;
    }
  }
}
