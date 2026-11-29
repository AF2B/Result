package io.github.af2b.result.spring;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponse;

/**
 * Describes an error as an RFC 9457 problem detail, whose status becomes the status of the
 * response. A {@code switch} over a sealed error type keeps the mapping exhaustive:
 *
 * {@snippet class=io.github.af2b.result.spring.snippets.SpringSnippetsTest region=mapper}
 *
 * @param <E> type of the error
 * @since 4
 */
@FunctionalInterface
public interface ProblemMapper<E> {

  /**
   * Describes one error.
   *
   * @param error the error, never {@code null}
   * @return the problem detail; its status is the status of the response
   */
  ProblemDetail toProblem(E error);

  /**
   * Describes the errors that are already Spring {@link ErrorResponse}s by their own body, and any
   * other error as a bare {@code 500 Internal Server Error}. The other errors are not shown, so
   * nothing internal reaches the client: map them with a mapper of your own instead.
   *
   * @return the mapper
   */
  static ProblemMapper<Object> errorResponses() {
    return error ->
        error instanceof ErrorResponse response
            ? response.getBody()
            : ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
  }
}
