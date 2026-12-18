package io.github.af2b.result;

import java.io.Serializable;
import java.util.Objects;

/**
 * An error with the steps that were running when it happened, innermost first, so that a failure
 * says where it came from without becoming an exception:
 *
 * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=context}
 *
 * <p>It is serializable when the error is.
 *
 * @param error the error
 * @param trail the steps, innermost first
 * @param <E> type of the error
 * @since 7
 */
public record ErrorContext<E>(E error, NonEmptyList<String> trail) implements Serializable {

  /** Rejects {@code null}. */
  public ErrorContext {
    Objects.requireNonNull(error, "error");
    Objects.requireNonNull(trail, "trail");
  }

  /**
   * Starts the trail of an error.
   *
   * @param error the error
   * @param step what was running
   * @param <E> type of the error
   * @return the error with its first step
   */
  public static <E> ErrorContext<E> of(E error, String step) {
    return new ErrorContext<>(error, NonEmptyList.of(Objects.requireNonNull(step, "step")));
  }

  /**
   * Adds an outer step to the trail.
   *
   * @param step what was running around the steps already in the trail
   * @return the error with the step at the end of its trail
   */
  public ErrorContext<E> within(String step) {
    return new ErrorContext<>(error, trail.append(Objects.requireNonNull(step, "step")));
  }

  /**
   * Finds the error inside any number of contexts, as {@code context} called more than once nests
   * them. Code that tells errors apart by their class, such as a mapper of HTTP statuses, reads
   * this error instead of the context:
   *
   * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=rootOf}
   *
   * @param error an error, which may be a context
   * @return the innermost error that is not a context, or {@code error} itself when it is not one
   * @since 9
   */
  public static Object rootOf(Object error) {
    Object root = Objects.requireNonNull(error, "error");
    while (root instanceof ErrorContext<?> context) {
      root = context.error();
    }
    return root;
  }

  /**
   * Describes the error with its trail, outermost step first, such as {@code "handling request:
   * loading order 42: NotFound[id=42]"}. An error that is itself an {@code ErrorContext}, as {@code
   * context} called twice gives, adds its own steps after these.
   *
   * @return the description
   */
  public String describe() {
    var description = new StringBuilder();
    trail.toList().reversed().forEach(step -> description.append(step).append(": "));
    return description
        .append(error instanceof ErrorContext<?> inner ? inner.describe() : error)
        .toString();
  }
}
