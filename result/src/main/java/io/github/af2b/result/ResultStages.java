package io.github.af2b.result;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.BiConsumer;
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
   * Records what was running when the error happened, once the stage completes, as {@link
   * Result#context(String)} does.
   *
   * @param stage the stage
   * @param step what was running, such as {@code "loading order 42"}
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the stage of the same success, or of the error with its first step
   * @throws NullPointerException if an argument is {@code null}
   * @since 9
   */
  public static <T, E> CompletionStage<Result<T, ErrorContext<E>>> context(
      CompletionStage<? extends Result<? extends T, ? extends E>> stage, String step) {
    Objects.requireNonNull(step, "step");
    return settled(stage).thenApply(result -> ResultStages.<T, E>widened(result).context(step));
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
   * Replaces one case of the error with a value, once the stage completes, and keeps the other
   * cases, as {@link Result#recover(Class, Function)} does.
   *
   * @param stage the stage
   * @param errorCase class of the errors to recover from
   * @param recovery builds the value from such an error; not called on a success or another error
   * @param <T> type of the value
   * @param <E> type of the error
   * @param <C> type of the errors to recover from
   * @return the stage of the same success, of a success built from an error of the case, or of the
   *     same error
   * @throws NullPointerException if an argument is {@code null}
   * @since 9
   */
  public static <T, E, C extends E> CompletionStage<Result<T, E>> recover(
      CompletionStage<? extends Result<? extends T, ? extends E>> stage,
      Class<C> errorCase,
      Function<? super C, ? extends T> recovery) {
    Objects.requireNonNull(errorCase, "errorCase");
    Objects.requireNonNull(recovery, "recovery");
    return settled(stage)
        .thenApply(result -> ResultStages.<T, E>widened(result).recover(errorCase, recovery));
  }

  /**
   * Tries an alternative that answers at once when the stage completes with an error, as {@link
   * Result#orElse(Function)} does.
   *
   * @param stage the stage
   * @param alternative the alternative; not called on a success
   * @param <T> type of the value
   * @param <E> type of the error
   * @param <F> type of the error of the alternative
   * @return the stage of the success, or of the result of the alternative
   * @throws NullPointerException if an argument is {@code null}
   * @since 9
   */
  public static <T, E, F> CompletionStage<Result<T, F>> orElse(
      CompletionStage<? extends Result<? extends T, ? extends E>> stage,
      Function<? super E, ? extends Result<? extends T, ? extends F>> alternative) {
    Objects.requireNonNull(alternative, "alternative");
    return settled(stage)
        .thenApply(result -> ResultStages.<T, E>widened(result).orElse(alternative));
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

  /**
   * Waits for the stages and turns their results into one, stopping at the first error to complete:
   * the other stages are then cancelled. Cancelling a stage does not interrupt the code that
   * computes it, such as the supplier of {@code CompletableFuture.supplyAsync}; it frees what waits
   * on it.
   *
   * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=failFast}
   *
   * @param stages the stages
   * @param <T> type of the values
   * @param <E> type of the error
   * @return a stage that completes with every value in the order of the stages, or with the first
   *     error to complete; it fails when a stage fails or completes with {@code null}, and the
   *     other stages are cancelled then too. Cancelling this stage, or completing it early, as
   *     {@code orTimeout} does, cancels the stages left as well
   * @since 7
   */
  // The callbacks only complete the answer, which carries every outcome: their own futures add
  // nothing to watch.
  @SuppressWarnings("FutureReturnValueIgnored")
  public static <T, E> CompletionStage<Result<List<T>, E>> sequenceFailFast(
      Iterable<? extends CompletionStage<? extends Result<? extends T, ? extends E>>> stages) {
    Objects.requireNonNull(stages, "stages");
    List<CompletableFuture<? extends Result<? extends T, ? extends E>>> futures = new ArrayList<>();
    for (var stage : stages) {
      futures.add(Objects.requireNonNull(stage, "stage").toCompletableFuture());
    }
    var answer = new CompletableFuture<Result<List<T>, E>>();
    // Once the answer is settled, by an error, a failure, a cancel or a timeout of the caller, the
    // stages left are of no use: cancelling a completed stage does nothing.
    answer.whenComplete((result, failure) -> cancelAll(futures));
    for (var future : futures) {
      future.whenComplete(stopAtFirstError(answer));
    }
    CompletableFuture.allOf(futures.toArray(CompletableFuture<?>[]::new))
        .thenRun(
            () -> answer.complete(Result.sequence(futures.stream().map(future -> future.join()))));
    return answer;
  }

  /**
   * Starts a step for every item and turns their results into one, stopping at the first error to
   * complete, as {@link #sequenceFailFast} does.
   *
   * @param items the items
   * @param step starts the step of an item
   * @param <A> type of the items
   * @param <B> type of the values
   * @param <E> type of the error
   * @return a stage that completes with every value in the order of the items, or the first error
   *     to complete
   * @throws NullPointerException if an argument is {@code null} or the step gives {@code null}; the
   *     stages started before are cancelled, as they are when the step throws
   * @since 7
   */
  public static <A, B, E> CompletionStage<Result<List<B>, E>> traverseFailFast(
      Iterable<? extends A> items,
      Function<? super A, ? extends CompletionStage<? extends Result<? extends B, ? extends E>>>
          step) {
    Objects.requireNonNull(items, "items");
    Objects.requireNonNull(step, "step");
    List<CompletionStage<? extends Result<? extends B, ? extends E>>> stages = new ArrayList<>();
    try {
      for (A item : items) {
        stages.add(Objects.requireNonNull(step.apply(item), "stage"));
      }
    } catch (RuntimeException failed) {
      // The steps already started would run on unobserved: stop them before giving up.
      cancelStarted(stages, failed);
      throw failed;
    }
    return sequenceFailFast(stages);
  }

  // Completes the answer with the first error or failure; the answer then cancels the stages left.
  // No pattern matching: a record pattern next to an if crashes the AlreadyChecked check of Error
  // Prone on JDK 21.
  private static <T, E> BiConsumer<Result<? extends T, ? extends E>, Throwable> stopAtFirstError(
      CompletableFuture<Result<List<T>, E>> answer) {
    return (result, failure) -> {
      if (failure != null) {
        answer.completeExceptionally(failure);
        return;
      }
      if (result == null) {
        answer.completeExceptionally(new NullPointerException("result"));
        return;
      }
      result.ifErr(error -> answer.complete(Result.err(error)));
    };
  }

  // Cancels the stages started before a failure. A stage that cannot become a CompletableFuture,
  // which CompletionStage allows, is left running and noted on the failure, which still goes on.
  static void cancelStarted(List<? extends CompletionStage<?>> stages, RuntimeException failure) {
    for (CompletionStage<?> stage : stages) {
      try {
        stage.toCompletableFuture().cancel(true);
      } catch (UnsupportedOperationException unsupported) {
        failure.addSuppressed(unsupported);
      }
    }
  }

  private static void cancelAll(List<? extends CompletableFuture<?>> futures) {
    futures.forEach(future -> future.cancel(true));
  }
}
