package io.github.af2b.result.micrometer;

import io.github.af2b.result.Result;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Observes a step that returns a result, such as for a timer and a span, and tags the observation
 * with the outcome and the type of the error:
 *
 * {@snippet
 *  class=io.github.af2b.result.micrometer.snippets.MicrometerSnippetsTest region=observation}
 *
 * <p>The observation gets two low-cardinality key values, which the handlers turn into the tags of
 * a timer and the attributes of a span: {@value #OUTCOME_KEY}, with the values of {@link
 * ResultMeter}, and {@value #ERROR_TYPE_KEY}, the type of the error or {@code none}. The error is
 * not under the {@code error} key of {@link ResultMeter}, as the meter handler of Micrometer writes
 * the exception there. An error is an expected outcome, so it does not mark the observation as
 * failed; an exception that the step throws does.
 *
 * @param <E> type of the errors
 * @since 9
 */
public final class ResultObservation<E> {

  /** Key that tells a success from an error: {@code success} or {@code error}. */
  public static final String OUTCOME_KEY = ResultMeter.OUTCOME_TAG;

  /** Key that holds the type of the error, or {@code none} on a success. */
  public static final String ERROR_TYPE_KEY = "error.type";

  private final ObservationRegistry registry;
  private final String name;
  private final Function<? super E, String> errorType;

  private ResultObservation(
      ObservationRegistry registry, String name, Function<? super E, String> errorType) {
    this.registry = registry;
    this.name = name;
    this.errorType = errorType;
  }

  /**
   * Observes steps, naming an error by its type: the name of an enum constant, otherwise the simple
   * name of its class, such as {@code NotFound} for a record of a sealed error.
   *
   * @param registry where the observations go
   * @param name the name of the observation, such as {@code "billing.invoice.close"}
   * @param <E> type of the errors
   * @return the observation of the steps
   */
  public static <E> ResultObservation<E> of(ObservationRegistry registry, String name) {
    return of(registry, name, ErrorTypes::typeOf);
  }

  /**
   * Observes steps, naming an error with a function.
   *
   * @param registry where the observations go
   * @param name the name of the observation, such as {@code "billing.invoice.close"}
   * @param errorType names the type of an error, from a small, fixed set
   * @param <E> type of the errors
   * @return the observation of the steps
   */
  public static <E> ResultObservation<E> of(
      ObservationRegistry registry, String name, Function<? super E, String> errorType) {
    return new ResultObservation<>(
        Objects.requireNonNull(registry, "registry"),
        Objects.requireNonNull(name, "name"),
        Objects.requireNonNull(errorType, "errorType"));
  }

  /**
   * Runs a step inside an observation, which is in scope while the step runs.
   *
   * @param step the step
   * @param <T> type of the value
   * @param <F> type of the error
   * @return the result of the step
   * @throws NullPointerException if the step gives {@code null} or its error is named {@code null}
   */
  public <T, F extends E> Result<T, F> observe(Supplier<Result<T, F>> step) {
    Objects.requireNonNull(step, "step");
    var observation = Observation.start(name, registry);
    var scope = observation.openScope();
    try {
      return tagged(observation, step.get());
    } catch (RuntimeException | Error failure) {
      observation.error(failure);
      throw failure;
    } finally {
      scope.close();
      observation.stop();
    }
  }

  /**
   * Runs an asynchronous step inside an observation, which is in scope while the step starts and
   * stops when the stage completes.
   *
   * @param step starts the step
   * @param <T> type of the value
   * @param <F> type of the error
   * @return the stage of the result of the step, which completes after the observation stops
   * @throws NullPointerException if the step gives {@code null}
   */
  public <T, F extends E> CompletionStage<Result<T, F>> observeAsync(
      Supplier<? extends CompletionStage<Result<T, F>>> step) {
    Objects.requireNonNull(step, "step");
    var observation = Observation.start(name, registry);
    CompletionStage<Result<T, F>> stage;
    var scope = observation.openScope();
    try {
      stage = Objects.requireNonNull(step.get(), "stage");
    } catch (RuntimeException | Error failure) {
      observation.error(failure);
      observation.stop();
      throw failure;
    } finally {
      scope.close();
    }
    return stage.handle((result, failure) -> {
      try {
        if (failure != null) {
          // A dependent stage wraps the failure: the observation records what failed.
          observation.error(
              failure instanceof CompletionException wrapped && wrapped.getCause() != null
                  ? wrapped.getCause()
                  : failure);
          throw failure instanceof RuntimeException unchecked
              ? unchecked
              : new CompletionException(failure);
        }
        return tagged(observation, result);
      } finally {
        observation.stop();
      }
    });
  }

  private <T, F extends E> Result<T, F> tagged(Observation observation, Result<T, F> result) {
    Objects.requireNonNull(result, "result");
    var error =
        result.fold(
            value -> ResultMeter.NO_ERROR,
            failure -> Objects.requireNonNull(errorType.apply(failure), "error type"));
    observation
        .lowCardinalityKeyValue(
            OUTCOME_KEY, result.isOk() ? ResultMeter.SUCCESS : ResultMeter.FAILURE)
        .lowCardinalityKeyValue(ERROR_TYPE_KEY, error);
    return result;
  }
}
