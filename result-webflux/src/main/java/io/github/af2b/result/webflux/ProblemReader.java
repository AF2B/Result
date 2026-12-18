package io.github.af2b.result.webflux;

import org.springframework.http.ProblemDetail;

/**
 * Reads the error of a failed response from its RFC 9457 problem detail: the inverse of a {@link
 * ProblemMapper}, for the clients of a service. A {@code switch} over the status, or over the type
 * of the problem, keeps the errors of the client typed:
 *
 * {@snippet class=io.github.af2b.result.webflux.snippets.ClientSnippetsTest region=reader}
 *
 * @param <E> type of the error
 * @since 9
 */
@FunctionalInterface
public interface ProblemReader<E> {

  /**
   * Reads one error.
   *
   * @param problem the problem detail of the response, never {@code null}; its status is the status
   *     of the response when the body does not say
   * @return the error, never {@code null}
   */
  E toError(ProblemDetail problem);

  /**
   * Keeps the problem detail itself as the error.
   *
   * @return the reader
   */
  static ProblemReader<ProblemDetail> problemDetails() {
    return problem -> problem;
  }
}
