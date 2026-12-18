package io.github.af2b.result.webflux;

import io.github.af2b.result.ErrorContext;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Describes an error as an RFC 9457 problem detail, whose status becomes the status of the
 * response. A {@code switch} over a sealed error type keeps the mapping exhaustive:
 *
 * {@snippet class=io.github.af2b.result.webflux.snippets.WebFluxSnippetsTest region=mapper}
 *
 * @param <E> type of the error
 * @since 6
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
   * Translates the problems of this mapper with the messages of an application, in the locale of
   * the request, as Spring does for its own exceptions:
   *
   * {@snippet class=io.github.af2b.result.webflux.snippets.WebFluxSnippetsTest region=localized}
   *
   * <p>The codes are those of Spring, named after the class of the error: {@code
   * problemDetail.title.} and {@code problemDetail.} followed by its binary name, such as {@code
   * problemDetail.com.example.OrderError$Closed}; an {@link ErrorContext} takes the codes of the
   * error it wraps. A message replaces the title or the detail of the problem; without one, the
   * problem stays as this mapper gives it.
   *
   * <p>The locale is that of the exchange, which WebFlux takes from {@code Accept-Language}, when
   * {@link ResultResponseHandler} is given this mapper itself; anywhere else, such as inside
   * another mapper, it is that of {@link LocaleContextHolder}.
   *
   * @param messages the messages, such as the {@code MessageSource} bean of the application
   * @return a mapper that translates the problems of this one
   * @since 9
   */
  // Spring Context is optional at run time, as for Spring WebFlux: an application that translates
  // its problems has it.
  @SuppressWarnings("exports")
  default ProblemMapper<E> localized(MessageSource messages) {
    return localized(messages, error -> null);
  }

  /**
   * Translates the problems of this mapper as {@link #localized(MessageSource)} does, with
   * arguments for the message of the detail, such as {@code {0}} for the identifier of an order.
   *
   * @param messages the messages, such as the {@code MessageSource} bean of the application
   * @param arguments gives the arguments of the detail of an error, or {@code null} for none
   * @return a mapper that translates the problems of this one
   * @since 9
   */
  @SuppressWarnings("exports")
  default ProblemMapper<E> localized(
      MessageSource messages, Function<? super E, Object @Nullable []> arguments) {
    return new LocalizedProblemMapper<>(this, messages, arguments, LocaleContextHolder::getLocale);
  }

  /**
   * Describes the errors that are already Spring {@link ErrorResponse}s by their own body, and any
   * other error as a bare {@code 500 Internal Server Error}. The other errors are not shown, so
   * nothing internal reaches the client: map them with a mapper of your own instead. An {@link
   * ErrorContext} is described by the error it wraps, and its steps are not shown.
   *
   * @return the mapper
   */
  static ProblemMapper<Object> errorResponses() {
    return error ->
        withoutContext(error) instanceof ErrorResponse response
            ? response.getBody()
            : ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
  }

  /**
   * Describes the errors by their own declaration, without a {@code switch}: an {@link
   * ErrorResponse} by its body, and an error whose class is annotated with {@link ResponseStatus}
   * by that status, with the reason of the annotation as the detail when it has one. Any other
   * error answers a bare {@code 500 Internal Server Error}, as with {@link #errorResponses()}. An
   * {@link ErrorContext} is described by the error it wraps, and its steps are not shown:
   *
   * {@snippet class=io.github.af2b.result.webflux.snippets.WebFluxSnippetsTest region=annotated}
   *
   * @return the mapper
   */
  static ProblemMapper<Object> responseStatuses() {
    return error -> {
      Object described = withoutContext(error);
      if (described instanceof ErrorResponse response) {
        return response.getBody();
      }
      ResponseStatus declared =
          AnnotatedElementUtils.findMergedAnnotation(described.getClass(), ResponseStatus.class);
      if (declared == null) {
        return ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
      }
      return declared.reason().isEmpty()
          ? ProblemDetail.forStatus(declared.code())
          : ProblemDetail.forStatusAndDetail(declared.code(), declared.reason());
    };
  }

  // The error that an ErrorContext wraps, which the mappers describe: the steps of the context stay
  // on the server, since they name internal work.
  private static Object withoutContext(Object error) {
    Object described = error;
    while (described instanceof ErrorContext<?> context) {
      described = context.error();
    }
    return described;
  }
}
