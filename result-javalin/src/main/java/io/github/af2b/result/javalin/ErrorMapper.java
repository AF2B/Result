package io.github.af2b.result.javalin;

import io.github.af2b.result.ErrorContext;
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
   * Describes the errors that are already an {@link HttpResponseException} with the status of an
   * error by their status and message, such as a {@code BadRequestResponse}, and any other error, a
   * {@code RedirectResponse} included, as a bare {@code 500 Internal Server Error} problem. The
   * other errors are not shown, so nothing internal reaches the client: map them with a mapper of
   * your own instead. An {@link ErrorContext} is described by the error it wraps, and its steps are
   * not shown.
   *
   * @return the mapper
   */
  static ErrorMapper<Object> httpResponseExceptions() {
    return error ->
        withoutContext(error) instanceof HttpResponseException exception
                && Problem.isError(exception.getStatus())
            ? Problem.of(exception.getStatus(), exception.getMessage())
            : Problem.of(HttpStatus.INTERNAL_SERVER_ERROR, null);
  }

  // The error that an ErrorContext wraps, which the mapper describes: the steps of the context stay
  // on the server, since they name internal work.
  private static Object withoutContext(Object error) {
    Object described = error;
    while (described instanceof ErrorContext<?> context) {
      described = context.error();
    }
    return described;
  }
}
