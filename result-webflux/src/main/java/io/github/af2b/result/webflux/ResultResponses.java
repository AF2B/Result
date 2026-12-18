package io.github.af2b.result.webflux;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

/**
 * Turns a result into a {@code ResponseEntity}, for the controllers that build their responses:
 *
 * {@snippet class=io.github.af2b.result.webflux.snippets.WebFluxSnippetsTest region=entity}
 *
 * <p>A success carries the value as the body; a success holding {@link Unit} has no body and
 * answers {@code 204 No Content}. A failure carries the problem detail of its error, as {@code
 * application/problem+json}, with the status of the problem.
 *
 * <p>The body is declared as {@code Object}, so it is written by its class: the elements of a
 * {@code List<Pet>} whose {@code Pet} has {@code @JsonTypeInfo} lose their type ids. Return the
 * result itself, which {@link ResultResponseHandler} writes with the type the method declares, or a
 * record that holds the list.
 *
 * @since 6
 */
public final class ResultResponses {

  private ResultResponses() {}

  /**
   * Answers {@code 200 OK} on a success.
   *
   * @param result the result
   * @param mapper describes the error
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the response
   */
  public static <T, E> ResponseEntity<Object> toResponse(
      Result<T, E> result, ProblemMapper<? super E> mapper) {
    return toResponse(result, HttpStatus.OK, mapper);
  }

  /**
   * Answers with a given status on a success, such as {@code 201 Created}.
   *
   * @param result the result
   * @param okStatus the status of a success that has a value
   * @param mapper describes the error
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the response
   * @throws NullPointerException if the mapper returns {@code null}
   */
  public static <T, E> ResponseEntity<Object> toResponse(
      Result<T, E> result, HttpStatusCode okStatus, ProblemMapper<? super E> mapper) {
    Objects.requireNonNull(result, "result");
    Objects.requireNonNull(okStatus, "okStatus");
    Objects.requireNonNull(mapper, "mapper");
    return switch (result) {
      case Result.Ok<T, E>(var value) when value == Unit.INSTANCE ->
          ResponseEntity.noContent().build();
      case Result.Ok<T, E>(var value) -> ResponseEntity.status(okStatus).body(value);
      case Result.Err<T, E>(var error) -> problem(mapper.toProblem(error));
    };
  }

  static ResponseEntity<Object> problem(ProblemDetail problem) {
    Objects.requireNonNull(problem, "problem");
    return ResponseEntity.status(problem.getStatus())
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(problem);
  }
}
