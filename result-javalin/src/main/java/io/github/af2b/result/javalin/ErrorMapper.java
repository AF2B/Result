package io.github.af2b.result.javalin;

import io.javalin.http.HttpResponseException;
import io.javalin.http.HttpStatus;

/**
 * Describes an error as the problem detail to answer. A {@code switch} over a sealed error type
 * keeps the mapping exhaustive:
 *
 * {@snippet class=io.github.af2b.result.javalin.snippets.JavalinSnippetsTest region=mapper}
 *
 * @param <E> type of the error
 * @since 9
 */
@FunctionalInterface
public interface ErrorMapper<E> {

  /**
   * Describes one error.
   *
   * @param error the error, never {@code null}
   * @return the problem, such as one of {@link Problem#of}
   */
  Problem toProblem(E error);

  /**
   * Describes the errors that are already an {@link HttpResponseException} by their status and
   * message, such as a {@code BadRequestResponse}, and any other error as a bare {@code 500
   * Internal Server Error} problem. The other errors are not shown, so nothing internal reaches the
   * client: map them with a mapper of your own instead.
   *
   * @return the mapper
   */
  static ErrorMapper<Object> httpResponseExceptions() {
    return error ->
        error instanceof HttpResponseException exception
            ? Problem.of(exception.getStatus(), exception.getMessage())
            : Problem.of(HttpStatus.INTERNAL_SERVER_ERROR, null);
  }
}
