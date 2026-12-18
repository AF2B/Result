package io.github.af2b.result.jaxrs;

import io.github.af2b.result.ErrorContext;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

/**
 * Describes an error as the response to send, as an {@code ExceptionMapper} does for an exception.
 * A {@code switch} over a sealed error type keeps the mapping exhaustive:
 *
 * {@snippet class=io.github.af2b.result.jaxrs.snippets.JaxrsSnippetsTest region=mapper}
 *
 * @param <E> type of the error
 * @since 6
 */
@FunctionalInterface
public interface ErrorMapper<E> {

  /**
   * Describes one error.
   *
   * @param error the error, never {@code null}
   * @return the response, such as one of {@link Problem#response}
   */
  Response toResponse(E error);

  /**
   * Describes the errors that are already a {@link WebApplicationException} by their own response,
   * when its status is that of a client or a server error, and any other error as a bare {@code 500
   * Internal Server Error} problem: an error never answers as a success or a redirection, such as
   * that of a {@code RedirectionException}. The other errors are not shown, so nothing internal
   * reaches the client: map them with a mapper of your own instead. An {@link ErrorContext} is
   * described by the error it wraps, and its steps are not shown.
   *
   * @return the mapper
   */
  static ErrorMapper<Object> webApplicationExceptions() {
    return error ->
        withoutContext(error) instanceof WebApplicationException exception
                && isError(exception.getResponse().getStatus())
            ? exception.getResponse()
            : Problem.response(Response.Status.INTERNAL_SERVER_ERROR, null);
  }

  // Whether a status is that of a client or a server error, the only ones an error answers with.
  private static boolean isError(int status) {
    return Response.Status.Family.familyOf(status) == Response.Status.Family.CLIENT_ERROR
        || Response.Status.Family.familyOf(status) == Response.Status.Family.SERVER_ERROR;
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
