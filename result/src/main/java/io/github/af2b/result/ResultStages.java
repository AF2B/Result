package io.github.af2b.result;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;

/**
 * Chains the steps of a {@code CompletionStage} that completes with a {@link Result}, without
 * opening both levels at every step:
 *
 * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=stages}
 *
 * <p>Every operation returns a new stage and leaves the given one unchanged. A stage that fails
 * with an exception fails the returned stage with the same exception, and a stage that completes
 * with {@code null} fails it with a {@code NullPointerException}: a result is never {@code null}.
 * The functions run in the thread that completes the stage, as {@code thenApply} does.
 *
 * @since 6
 */
public final class ResultStages {

  private ResultStages() {}

  /**
   * Transforms the value once the stage completes.
   *
   * @param stage the stage
   * @param mapper transforms the value; not called on an error
   * @param <T> type of the value
   * @param <E> type of the error
   * @param <U> type of the new value
   * @return the stage of the transformed result
   * @throws NullPointerException if an argument is {@code null}
   */
  public static <T, E, U> CompletionStage<Result<U, E>> map(
      CompletionStage<? extends Result<? extends T, ? extends E>> stage,
      Function<? super T, ? extends U> mapper) {
    Objects.requireNonNull(mapper, "mapper");
    return settled(stage).thenApply(result -> ResultStages.<T, E>widened(result).map(mapper));
  }

  /**
   * Transforms the error once the stage completes.
   *
   * @param stage the stage
   * @param mapper transforms the error; not called on a success
   * @param <T> type of the value
   * @param <E> type of the error
   * @param <F> type of the new error
   * @return the stage of the transformed result
   * @throws NullPointerException if an argument is {@code null}
   */
  public static <T, E, F> CompletionStage<Result<T, F>> mapError(
      CompletionStage<? extends Result<? extends T, ? extends E>> stage,
      Function<? super E, ? extends F> mapper) {
    Objects.requireNonNull(mapper, "mapper");
    return settled(stage).thenApply(result -> ResultStages.<T, E>widened(result).mapError(mapper));
  }

  /**
   * Chains a step that answers at once, once the stage completes.
   *
   * @param stage the stage
   * @param step the next step; not called on an error
   * @param <T> type of the value
   * @param <E> type of the error
   * @param <U> type of the value of the step
   * @return the stage of the result of the step, or of the first error
   * @throws NullPointerException if an argument is {@code null}
   */
  public static <T, E, U> CompletionStage<Result<U, E>> flatMap(
      CompletionStage<? extends Result<? extends T, ? extends E>> stage,
      Function<? super T, ? extends Result<? extends U, ? extends E>> step) {
    Objects.requireNonNull(step, "step");
    return settled(stage).thenApply(result -> ResultStages.<T, E>widened(result).flatMap(step));
  }

  /**
   * Chains a step that answers later, once the stage completes. The step starts only after a
   * success, so steps run one after the other.
   *
   * @param stage the stage
   * @param step the next step; not called on an error
   * @param <T> type of the value
   * @param <E> type of the error
   * @param <U> type of the value of the step
   * @return the stage of the result of the step, or of the first error
   * @throws NullPointerException if an argument is {@code null}, or if the step returns {@code
   *     null}
   */
  public static <T, E, U> CompletionStage<Result<U, E>> compose(
      CompletionStage<? extends Result<? extends T, ? extends E>> stage,
      Function<? super T, ? extends CompletionStage<? extends Result<? extends U, ? extends E>>>
          step) {
    Objects.requireNonNull(step, "step");
    return settled(stage)
        .thenCompose(result ->
            switch (ResultStages.<T, E>widened(result)) {
              case Result.Ok<T, E>(var value) ->
                  settled(Objects.requireNonNull(step.apply(value), "step"))
                      .thenApply(ResultStages::<U, E>widened);
              case Result.Err<T, E>(var error) ->
                  CompletableFuture.completedStage(Result.<U, E>err(error));
            });
  }

  /**
   * Replaces an error with a value, once the stage completes.
   *
   * @param stage the stage
   * @param recovery builds the value from the error; not called on a success
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the stage of a success
   * @throws NullPointerException if an argument is {@code null}
   */
  public static <T, E> CompletionStage<Result<T, E>> recover(
      CompletionStage<? extends Result<? extends T, ? extends E>> stage,
      Function<? super E, ? extends T> recovery) {
    Objects.requireNonNull(recovery, "recovery");
    return settled(stage).thenApply(result -> ResultStages.<T, E>widened(result).recover(recovery));
  }

  /**
   * Tries an alternative that answers later when the stage completes with an error, such as a
   * second source.
   *
   * @param stage the stage
   * @param alternative the alternative; not called on a success
   * @param <T> type of the value
   * @param <E> type of the error
   * @param <F> type of the error of the alternative
   * @return the stage of the success, or of the result of the alternative
   * @throws NullPointerException if an argument is {@code null}, or if the alternative returns
   *     {@code null}
   */
  public static <T, E, F> CompletionStage<Result<T, F>> orElseCompose(
      CompletionStage<? extends Result<? extends T, ? extends E>> stage,
      Function<? super E, ? extends CompletionStage<? extends Result<? extends T, ? extends F>>>
          alternative) {
    Objects.requireNonNull(alternative, "alternative");
    return settled(stage)
        .thenCompose(result ->
            switch (ResultStages.<T, E>widened(result)) {
              case Result.Ok<T, E>(var value) ->
                  CompletableFuture.completedStage(Result.<T, F>ok(value));
              case Result.Err<T, E>(var error) ->
                  settled(Objects.requireNonNull(alternative.apply(error), "alternative"))
                      .thenApply(ResultStages::<T, F>widened);
            });
  }

  // Reads a stage of a subtype as a stage of the supertype: a stage only produces values.
  @SuppressWarnings("unchecked")
  private static <R> CompletionStage<R> settled(CompletionStage<? extends R> stage) {
    return (CompletionStage<R>) Objects.requireNonNull(stage, "stage");
  }

  // A result is immutable, so reading it at wider types is safe. It is never null.
  @SuppressWarnings("unchecked")
  private static <T, E> Result<T, E> widened(Result<? extends T, ? extends E> result) {
    return (Result<T, E>) Objects.requireNonNull(result, "result");
  }
}
