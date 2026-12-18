package io.github.af2b.result.spring.batch;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.batch.core.listener.SkipListener;
import org.springframework.batch.infrastructure.item.ItemProcessor;

/**
 * Lets a Spring Batch step process its items into results, and skip the items whose result is an
 * error:
 *
 * {@snippet class=io.github.af2b.result.spring.batch.snippets.BatchSnippetsTest region=step}
 *
 * <p>The processor of {@link #processor} passes the value of a success on to the writer, and throws
 * an {@link ErrorResultException} for an error. A fault-tolerant step that skips that exception
 * skips the item, up to its skip limit, and the listener of {@link #onError} receives the item and
 * its error. A step past its skip limit fails, which stops a file with too many invalid lines.
 *
 * @since 9
 */
public final class BatchResults {

  private BatchResults() {}

  /**
   * An item processor that processes each item into a result.
   *
   * @param process processes one item
   * @param <I> type of the item read
   * @param <O> type of the item written
   * @return the processor, which throws {@link ErrorResultException} when the result is an error
   */
  public static <I, O> ItemProcessor<I, O> processor(
      Function<? super I, ? extends Result<? extends O, ?>> process) {
    Objects.requireNonNull(process, "process");
    return item ->
        switch (Objects.requireNonNull(process.apply(item), "result")) {
          case Result.Ok<? extends O, ?>(var value) -> value;
          case Result.Err<? extends O, ?>(var error) -> throw new ErrorResultException(error);
        };
  }

  /**
   * A skip listener that hands each item skipped for an error to a listener. The items skipped for
   * an exception, and those skipped when read or written, are left to the other listeners.
   *
   * @param errorType the class of the errors that the processor returns; an error with a context,
   *     from {@code Result.context}, is matched by the error inside it, as {@code
   *     ErrorContext.rootOf} gives it, unless {@code errorType} is {@code ErrorContext}
   * @param listener receives each item and its error
   * @param <I> type of the item read
   * @param <O> type of the item written
   * @param <E> type of the error
   * @return the skip listener, which fails the step with an {@link IllegalStateException} when an
   *     error, or the error inside its context, is not of {@code errorType}
   */
  public static <I, O, E> SkipListener<I, O> onError(
      Class<E> errorType, ErrorListener<? super I, ? super E> listener) {
    Objects.requireNonNull(errorType, "errorType");
    Objects.requireNonNull(listener, "listener");
    return new SkipListener<>() {
      @Override
      public void onSkipInProcess(I item, Throwable exception) {
        ErrorResultException.errorOf(exception)
            .ifPresent(error -> deliver(item, error, errorType, listener));
      }
    };
  }

  private static <I, E> void deliver(
      I item, Object error, Class<E> errorType, ErrorListener<? super I, ? super E> listener) {
    // An error that carries a context is matched by the error inside it, unless the listener
    // takes the context itself.
    Object matched = errorType.isInstance(error) ? error : ErrorContext.rootOf(error);
    if (!errorType.isInstance(matched)) {
      throw new IllegalStateException(
          "The processor returned an error of type "
              + matched.getClass().getName()
              + ", not "
              + errorType.getName());
    }
    try {
      listener.onError(item, errorType.cast(matched));
    } catch (RuntimeException failure) {
      throw failure;
    } catch (Exception failure) {
      if (failure instanceof InterruptedException) {
        // The step fails, but the thread stays interrupted for whoever waits on it.
        Thread.currentThread().interrupt();
      }
      throw new IllegalStateException("The error listener failed", failure);
    }
  }
}
