package io.github.af2b.result.webflux;

import io.github.af2b.result.ErrorContext;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponse;

// Describes an error with another mapper, then replaces the title and the detail with the messages
// of the error class, when the source has them. The problem of the mapper is copied first, since a
// mapper may return the same instance, or the body of an exception, for every error. WebFlux binds
// no locale to the thread: the handler of results asks for the mapper of the locale of each
// exchange with in(locale).
final class LocalizedProblemMapper<E> implements ProblemMapper<E> {

  private final ProblemMapper<E> mapper;
  private final MessageSource messages;
  private final Function<? super E, Object @Nullable []> arguments;
  private final Supplier<Locale> locale;

  LocalizedProblemMapper(
      ProblemMapper<E> mapper,
      MessageSource messages,
      Function<? super E, Object @Nullable []> arguments,
      Supplier<Locale> locale) {
    this.mapper = mapper;
    this.messages = Objects.requireNonNull(messages, "messages");
    this.arguments = Objects.requireNonNull(arguments, "arguments");
    this.locale = locale;
  }

  // The same translations, in a given locale.
  LocalizedProblemMapper<E> in(Locale fixed) {
    return new LocalizedProblemMapper<>(mapper, messages, arguments, () -> fixed);
  }

  @Override
  public ProblemDetail toProblem(E error) {
    var problem = copy(Objects.requireNonNull(mapper.toProblem(error), "problem"));
    var current = locale.get();
    Class<?> type = withoutContext(error).getClass();
    String title =
        messages.getMessage(ErrorResponse.getDefaultTitleMessageCode(type), null, null, current);
    if (title != null) {
      problem.setTitle(title);
    }
    String detail =
        messages.getMessage(
            ErrorResponse.getDefaultDetailMessageCode(type, null),
            arguments.apply(error),
            null,
            current);
    if (detail != null) {
      problem.setDetail(detail);
    }
    return problem;
  }

  // The messages of an ErrorContext are those of the error it wraps: the context adds steps, not a
  // kind of error.
  private static Object withoutContext(Object error) {
    Object described = error;
    while (described instanceof ErrorContext<?> context) {
      described = context.error();
    }
    return described;
  }

  private static ProblemDetail copy(ProblemDetail original) {
    var copy = ProblemDetail.forStatus(original.getStatus());
    copy.setType(original.getType());
    copy.setTitle(original.getTitle());
    copy.setDetail(original.getDetail());
    copy.setInstance(original.getInstance());
    Map<String, Object> properties = original.getProperties();
    if (properties != null) {
      properties.forEach(copy::setProperty);
    }
    return copy;
  }
}
