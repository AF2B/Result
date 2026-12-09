package io.github.af2b.result.spring;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ResponseStatus;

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

  /**
   * Describes the errors by their own declaration, without a {@code switch}: an {@link
   * ErrorResponse} by its body, and an error whose class is annotated with {@link ResponseStatus}
   * by that status, with the reason of the annotation as the detail when it has one. Any other
   * error answers a bare {@code 500 Internal Server Error}, as with {@link #errorResponses()}:
   *
   * {@snippet class=io.github.af2b.result.spring.snippets.SpringSnippetsTest region=annotated}
   *
   * @return the mapper
   * @since 6
   */
  static ProblemMapper<Object> responseStatuses() {
    return error -> {
      if (error instanceof ErrorResponse response) {
        return response.getBody();
      }
      ResponseStatus declared =
          AnnotatedElementUtils.findMergedAnnotation(error.getClass(), ResponseStatus.class);
      if (declared == null) {
        return ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
      }
      return declared.reason().isEmpty()
          ? ProblemDetail.forStatus(declared.code())
          : ProblemDetail.forStatusAndDetail(declared.code(), declared.reason());
    };
  }
}
