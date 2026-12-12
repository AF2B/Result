package io.github.af2b.result.micrometer;

import io.github.af2b.result.Result;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Objects;
import java.util.function.Function;

/**
 * Counts the results of a step in one counter, tagged with the outcome and the type of the error:
 *
 * {@snippet class=io.github.af2b.result.micrometer.snippets.MicrometerSnippetsTest region=meter}
 *
 * <p>Every distinct error type becomes a time series: name types from a small, fixed set, such as
 * the cases of a sealed error, and never from values such as an identifier or a message.
 *
 * @param <E> type of the errors
 * @since 7
 */
public final class ResultMeter<E> {

  /** Tag that tells a success from an error. */
  public static final String OUTCOME_TAG = "outcome";

  /** Tag that holds the type of the error. */
  public static final String ERROR_TAG = "error";

  /** Value of the outcome tag for a success. */
  public static final String SUCCESS = "success";

  /** Value of the outcome tag for an error. */
  public static final String FAILURE = "error";

  /** Value of the error tag for a success. */
  public static final String NO_ERROR = "none";

  private final MeterRegistry registry;
  private final String name;
  private final Function<? super E, String> errorType;

  private ResultMeter(MeterRegistry registry, String name, Function<? super E, String> errorType) {
    this.registry = registry;
    this.name = name;
    this.errorType = errorType;
  }

  /**
   * Counts results, naming an error by its type: the name of an enum constant, otherwise the simple
   * name of its class, such as {@code NotFound} for a record of a sealed error.
   *
   * @param registry where the counter lives
   * @param name the name of the counter, such as {@code "billing.invoice.close"}
   * @param <E> type of the errors
   * @return the meter
   */
  public static <E> ResultMeter<E> of(MeterRegistry registry, String name) {
    return of(registry, name, ResultMeter::typeOf);
  }

  /**
   * Counts results, naming an error with a function.
   *
   * @param registry where the counter lives
   * @param name the name of the counter, such as {@code "billing.invoice.close"}
   * @param errorType names the type of an error, from a small, fixed set
   * @param <E> type of the errors
   * @return the meter
   */
  public static <E> ResultMeter<E> of(
      MeterRegistry registry, String name, Function<? super E, String> errorType) {
    return new ResultMeter<>(
        Objects.requireNonNull(registry, "registry"),
        Objects.requireNonNull(name, "name"),
        Objects.requireNonNull(errorType, "errorType"));
  }

  /**
   * Counts a result and gives it back, so it reads inside a chain.
   *
   * @param result the result
   * @param <T> type of the value
   * @param <F> type of the error
   * @return the same result
   * @throws NullPointerException if the result is {@code null} or its error is named {@code null}
   */
  public <T, F extends E> Result<T, F> record(Result<T, F> result) {
    Objects.requireNonNull(result, "result");
    // A fold, not a switch: javac 21 crashes on a record pattern whose error type is a type
    // variable, and a type pattern for the success leaves a binding unread.
    Counter.Builder counter =
        result.fold(
            value -> Counter.builder(name).tag(OUTCOME_TAG, SUCCESS).tag(ERROR_TAG, NO_ERROR),
            error ->
                Counter.builder(name)
                    .tag(OUTCOME_TAG, FAILURE)
                    .tag(ERROR_TAG, Objects.requireNonNull(errorType.apply(error), "error type")));
    counter.register(registry).increment();
    return result;
  }

  private static String typeOf(Object error) {
    if (error instanceof Enum<?> constant) {
      return constant.name();
    }
    var simpleName = error.getClass().getSimpleName();
    return simpleName.isEmpty() ? error.getClass().getName() : simpleName;
  }
}
