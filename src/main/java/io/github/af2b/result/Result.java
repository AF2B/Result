package io.github.af2b.result;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collector;
import java.util.stream.Collectors;

/**
 * Outcome of an operation that may fail in an expected way: either an {@link Ok} with a value or an
 * {@link Err} with an error.
 *
 * <p>The interface is sealed, so a {@code switch} that covers both cases needs no {@code default},
 * and the compiler rejects one that forgets a case:
 *
 * <pre>{@code
 * String message = switch (result) {
 *   case Result.Ok<Integer, String>(var value) -> "got " + value;
 *   case Result.Err<Integer, String>(var error) -> "failed: " + error;
 * };
 * }</pre>
 *
 * <p>Values and errors are never {@code null}: use {@link Unit} for a success without a value.
 * Results are immutable.
 *
 * @param <T> type of the value
 * @param <E> type of the error
 */
public sealed interface Result<T, E> {

  /**
   * A success.
   *
   * @param value the value, never {@code null}
   * @param <T> type of the value
   * @param <E> type of the error
   */
  record Ok<T, E>(T value) implements Result<T, E> {
    /** Rejects a {@code null} value. */
    public Ok {
      Objects.requireNonNull(value, "value");
    }
  }

  /**
   * A failure.
   *
   * @param error the error, never {@code null}
   * @param <T> type of the value
   * @param <E> type of the error
   */
  record Err<T, E>(E error) implements Result<T, E> {
    /** Rejects a {@code null} error. */
    public Err {
      Objects.requireNonNull(error, "error");
    }
  }

  /**
   * An action that produces a value and may throw.
   *
   * @param <T> type of the value
   * @param <X> type of the exception
   */
  @FunctionalInterface
  interface Attempt<T, X extends Exception> {
    /**
     * Runs the action.
     *
     * @return the value
     * @throws X when the action fails
     */
    T run() throws X;
  }

  /**
   * An action that produces nothing and may throw.
   *
   * @param <X> type of the exception
   */
  @FunctionalInterface
  interface Action<X extends Exception> {
    /**
     * Runs the action.
     *
     * @throws X when the action fails
     */
    void run() throws X;
  }

  /**
   * Builds a success.
   *
   * @param value the value
   * @param <T> type of the value
   * @param <E> type of the error
   * @return an {@link Ok}
   * @throws NullPointerException if the value is {@code null}
   */
  static <T, E> Result<T, E> ok(T value) {
    return new Ok<>(value);
  }

  /**
   * Builds a success without a value.
   *
   * @param <E> type of the error
   * @return an {@link Ok} holding {@link Unit#INSTANCE}
   */
  static <E> Result<Unit, E> ok() {
    return new Ok<>(Unit.INSTANCE);
  }

  /**
   * Builds a failure.
   *
   * @param error the error
   * @param <T> type of the value
   * @param <E> type of the error
   * @return an {@link Err}
   * @throws NullPointerException if the error is {@code null}
   */
  static <T, E> Result<T, E> err(E error) {
    return new Err<>(error);
  }

  /**
   * Turns absence into an error.
   *
   * @param optional the optional value
   * @param onEmpty builds the error, called only when the value is absent
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the value as an {@link Ok}, or the error as an {@link Err}
   */
  static <T, E> Result<T, E> fromOptional(
      Optional<? extends T> optional, Supplier<? extends E> onEmpty) {
    Objects.requireNonNull(optional, "optional");
    Objects.requireNonNull(onEmpty, "onEmpty");
    return optional
        .<Result<T, E>>map(value -> new Ok<>(value))
        .orElseGet(() -> new Err<>(onEmpty.get()));
  }

  /**
   * Runs an action and captures the exception it is expected to throw. This is the bridge to code
   * that reports failure with exceptions.
   *
   * <p>Any other exception propagates. A captured {@link InterruptedException} restores the
   * interrupt flag of the thread.
   *
   * @param expected class of the exception that becomes an error, subclasses included
   * @param action the action
   * @param <T> type of the value
   * @param <X> type of the expected exception
   * @return the value as an {@link Ok}, or the expected exception as an {@link Err}
   * @throws NullPointerException if the action returns {@code null}, whatever is expected
   */
  static <T, X extends Exception> Result<T, X> attempt(
      Class<X> expected, Attempt<? extends T, ? extends X> action) {
    Objects.requireNonNull(expected, "expected");
    Objects.requireNonNull(action, "action");
    T value;
    try {
      value = action.run();
    } catch (Exception thrown) {
      return new Err<>(captured(expected, thrown));
    }
    // Built outside the try, so that a null value is never captured as an error.
    return new Ok<>(value);
  }

  /**
   * Like {@link #attempt}, for an action that produces nothing.
   *
   * @param expected class of the exception that becomes an error, subclasses included
   * @param action the action
   * @param <X> type of the expected exception
   * @return a success without a value, or the expected exception as an {@link Err}
   */
  static <X extends Exception> Result<Unit, X> attemptRun(
      Class<X> expected, Action<? extends X> action) {
    Objects.requireNonNull(action, "action");
    return attempt(
        expected,
        () -> {
          action.run();
          return Unit.INSTANCE;
        });
  }

  /**
   * Applies a fallible function to every item, in order, stopping at the first error.
   *
   * @param items the items
   * @param transform the fallible function
   * @param <A> type of the items
   * @param <B> type of the produced values
   * @param <E> type of the error
   * @return every value in an unmodifiable list, or the first error
   */
  static <A, B, E> Result<List<B>, E> traverse(
      Iterable<? extends A> items,
      Function<? super A, ? extends Result<? extends B, ? extends E>> transform) {
    Objects.requireNonNull(items, "items");
    Objects.requireNonNull(transform, "transform");
    var values = new ArrayList<B>();
    for (A item : items) {
      Result<B, E> outcome = narrow(transform.apply(item));
      switch (outcome) {
        case Ok<B, E>(var value) -> values.add(value);
        case Err<B, E>(var error) -> {
          return new Err<>(error);
        }
      }
    }
    return new Ok<>(List.copyOf(values));
  }

  /**
   * Turns many results into one, stopping at the first error.
   *
   * @param results the results
   * @param <T> type of the values
   * @param <E> type of the error
   * @return every value in an unmodifiable list, or the first error
   */
  static <T, E> Result<List<T>, E> sequence(
      Iterable<? extends Result<? extends T, ? extends E>> results) {
    return traverse(results, result -> result);
  }

  /**
   * Applies a fallible function to every item and keeps every error, as validating a whole file
   * requires.
   *
   * @param items the items
   * @param transform the fallible function
   * @param <A> type of the items
   * @param <B> type of the produced values
   * @param <E> type of the errors
   * @return every value when all succeed, otherwise every error in order
   */
  static <A, B, E> Result<List<B>, NonEmptyList<E>> traverseAll(
      Iterable<? extends A> items,
      Function<? super A, ? extends Result<? extends B, ? extends E>> transform) {
    Objects.requireNonNull(items, "items");
    Objects.requireNonNull(transform, "transform");
    var outcomes = new ArrayList<Result<B, E>>();
    for (A item : items) {
      outcomes.add(narrow(transform.apply(item)));
    }
    Partition<B, E> split = Result.<B, E>partition(outcomes);
    return NonEmptyList.<E>from(split.errors())
        .<Result<List<B>, NonEmptyList<E>>>map(errors -> new Err<>(errors))
        .orElseGet(() -> new Ok<>(split.values()));
  }

  /**
   * Turns many results into one and keeps every error.
   *
   * @param results the results
   * @param <T> type of the values
   * @param <E> type of the errors
   * @return every value when all succeed, otherwise every error in order
   */
  static <T, E> Result<List<T>, NonEmptyList<E>> sequenceAll(
      Iterable<? extends Result<? extends T, ? extends E>> results) {
    return traverseAll(results, result -> result);
  }

  /**
   * Splits many results into values and errors.
   *
   * @param results the results
   * @param <T> type of the values
   * @param <E> type of the errors
   * @return both sides, each in its original order
   */
  static <T, E> Partition<T, E> partition(
      Iterable<? extends Result<? extends T, ? extends E>> results) {
    Objects.requireNonNull(results, "results");
    var values = new ArrayList<T>();
    var errors = new ArrayList<E>();
    for (var result : results) {
      switch (Result.<T, E>narrow(result)) {
        case Ok<T, E>(var value) -> values.add(value);
        case Err<T, E>(var error) -> errors.add(error);
      }
    }
    return new Partition<>(values, errors);
  }

  /**
   * Combines two independent results and keeps both errors when both fail. To stop at the first
   * error instead, use {@link #zip}.
   *
   * @param first the first result
   * @param second the second result
   * @param combiner combines both values; called only when both succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <R> type of the combined value
   * @param <E> type of the errors
   * @return the combined value, or every error
   * @throws NullPointerException if the combiner returns {@code null}
   */
  static <A, B, R, E> Result<R, NonEmptyList<E>> zipAll(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      BiFunction<? super A, ? super B, ? extends R> combiner) {
    Objects.requireNonNull(combiner, "combiner");
    Result<A, E> left = narrow(first);
    Result<B, E> right = narrow(second);
    return switch (left) {
      case Ok<A, E>(var leftValue) ->
          switch (right) {
            case Ok<B, E>(var rightValue) -> new Ok<>(combiner.apply(leftValue, rightValue));
            case Err<B, E>(var rightError) -> new Err<>(NonEmptyList.of(rightError));
          };
      case Err<A, E>(var leftError) ->
          switch (right) {
            case Ok<B, E> success -> new Err<>(NonEmptyList.of(leftError));
            case Err<B, E>(var rightError) ->
                new Err<>(new NonEmptyList<>(leftError, List.of(rightError)));
          };
    };
  }

  /**
   * Collects a stream of results, giving the first error in encounter order. The whole stream is
   * consumed.
   *
   * @param <T> type of the values
   * @param <E> type of the error
   * @return the collector
   */
  static <T, E> Collector<Result<? extends T, ? extends E>, ?, Result<List<T>, E>> toResultList() {
    return Collectors.collectingAndThen(
        Collectors.<Result<? extends T, ? extends E>>toList(),
        results -> Result.<T, E>sequence(results));
  }

  /**
   * Collects a stream of results into values and errors.
   *
   * @param <T> type of the values
   * @param <E> type of the errors
   * @return the collector
   */
  static <T, E> Collector<Result<? extends T, ? extends E>, ?, Partition<T, E>> toPartition() {
    return Collectors.collectingAndThen(
        Collectors.<Result<? extends T, ? extends E>>toList(),
        results -> Result.<T, E>partition(results));
  }

  /**
   * Transforms the value.
   *
   * @param mapper transforms the value; not called on an error
   * @param <U> type of the new value
   * @return the transformed success, or the same error
   * @throws NullPointerException if the mapper returns {@code null}
   */
  default <U> Result<U, E> map(Function<? super T, ? extends U> mapper) {
    Objects.requireNonNull(mapper, "mapper");
    return switch (this) {
      case Ok<T, E>(var value) -> new Ok<>(mapper.apply(value));
      case Err<T, E>(var error) -> new Err<>(error);
    };
  }

  /**
   * Transforms the error.
   *
   * @param mapper transforms the error; not called on a success
   * @param <F> type of the new error
   * @return the same success, or the transformed error
   * @throws NullPointerException if the mapper returns {@code null}
   */
  default <F> Result<T, F> mapError(Function<? super E, ? extends F> mapper) {
    Objects.requireNonNull(mapper, "mapper");
    return switch (this) {
      case Ok<T, E>(var value) -> new Ok<>(value);
      case Err<T, E>(var error) -> new Err<>(mapper.apply(error));
    };
  }

  /**
   * Transforms the error into a given, usually wider, type. It reads better than a type witness
   * when the mapper builds one case of a sealed error:
   *
   * <pre>{@code
   * result.mapErrorTo(AgeError.class, thrown -> new NotANumber(text))
   * }</pre>
   *
   * @param errorType class of the new error
   * @param mapper transforms the error; not called on a success
   * @param <F> type of the new error
   * @return the same success, or the transformed error
   * @throws NullPointerException if the mapper returns {@code null}
   */
  default <F> Result<T, F> mapErrorTo(Class<F> errorType, Function<? super E, ? extends F> mapper) {
    Objects.requireNonNull(errorType, "errorType");
    Objects.requireNonNull(mapper, "mapper");
    return switch (this) {
      case Ok<T, E>(var value) -> new Ok<>(value);
      case Err<T, E>(var error) ->
          new Err<>(errorType.cast(Objects.requireNonNull(mapper.apply(error), "error")));
    };
  }

  /**
   * Chains another fallible step.
   *
   * @param next the following step; not called on an error
   * @param <U> type of the new value
   * @return the result of the step, or the same error
   * @throws NullPointerException if the step returns {@code null}
   */
  default <U> Result<U, E> flatMap(
      Function<? super T, ? extends Result<? extends U, ? extends E>> next) {
    Objects.requireNonNull(next, "next");
    return switch (this) {
      case Ok<T, E>(var value) -> narrow(next.apply(value));
      case Err<T, E>(var error) -> new Err<>(error);
    };
  }

  /**
   * Combines this result with another, stopping at the first error. To keep both errors, use {@link
   * #zipAll}.
   *
   * @param other the other result
   * @param combiner combines both values; called only when both succeed
   * @param <U> type of the other value
   * @param <R> type of the combined value
   * @return the combined value, or the first error
   * @throws NullPointerException if the combiner returns {@code null}
   */
  default <U, R> Result<R, E> zip(
      Result<? extends U, ? extends E> other,
      BiFunction<? super T, ? super U, ? extends R> combiner) {
    Result<U, E> second = narrow(other);
    Objects.requireNonNull(combiner, "combiner");
    return flatMap(value -> second.map(otherValue -> combiner.apply(value, otherValue)));
  }

  /**
   * Rejects a value that does not satisfy a condition.
   *
   * @param predicate the condition; not called on an error
   * @param onRejected builds the error from the rejected value
   * @return the same result, or the error of the rejection
   * @throws NullPointerException if the rejection builds {@code null}
   */
  default Result<T, E> filter(
      Predicate<? super T> predicate, Function<? super T, ? extends E> onRejected) {
    Objects.requireNonNull(predicate, "predicate");
    Objects.requireNonNull(onRejected, "onRejected");
    return switch (this) {
      case Ok<T, E>(var value) when !predicate.test(value) -> new Err<>(onRejected.apply(value));
      case Ok<T, E> success -> success;
      case Err<T, E> failure -> failure;
    };
  }

  /**
   * Observes the value, to log it for instance.
   *
   * @param observer receives the value; not called on an error
   * @return this result
   */
  default Result<T, E> peek(Consumer<? super T> observer) {
    Objects.requireNonNull(observer, "observer");
    switch (this) {
      case Ok<T, E>(var value) -> observer.accept(value);
      case Err<T, E> failure -> {}
    }
    return this;
  }

  /**
   * Observes the error, to log it for instance.
   *
   * @param observer receives the error; not called on a success
   * @return this result
   */
  default Result<T, E> peekError(Consumer<? super E> observer) {
    Objects.requireNonNull(observer, "observer");
    switch (this) {
      case Ok<T, E> success -> {}
      case Err<T, E>(var error) -> observer.accept(error);
    }
    return this;
  }

  /**
   * Switches to an alternative after a failure.
   *
   * @param alternative builds the alternative from the error; not called on a success
   * @param <F> type of the new error
   * @return the same success, or the alternative
   * @throws NullPointerException if the alternative is {@code null}
   */
  default <F> Result<T, F> orElse(
      Function<? super E, ? extends Result<? extends T, ? extends F>> alternative) {
    Objects.requireNonNull(alternative, "alternative");
    return switch (this) {
      case Ok<T, E>(var value) -> new Ok<>(value);
      case Err<T, E>(var error) -> narrow(alternative.apply(error));
    };
  }

  /**
   * Turns a failure into a success.
   *
   * @param recovery builds a value from the error; not called on a success
   * @return a success in both cases
   * @throws NullPointerException if the recovery returns {@code null}
   */
  default Result<T, E> recover(Function<? super E, ? extends T> recovery) {
    Objects.requireNonNull(recovery, "recovery");
    return switch (this) {
      case Ok<T, E> success -> success;
      case Err<T, E>(var error) -> new Ok<>(recovery.apply(error));
    };
  }

  /**
   * Handles both cases and produces one value.
   *
   * @param onOk handles the value
   * @param onErr handles the error
   * @param <R> type of the produced value
   * @return what the chosen handler returns
   */
  default <R> R fold(
      Function<? super T, ? extends R> onOk, Function<? super E, ? extends R> onErr) {
    Objects.requireNonNull(onOk, "onOk");
    Objects.requireNonNull(onErr, "onErr");
    return switch (this) {
      case Ok<T, E>(var value) -> onOk.apply(value);
      case Err<T, E>(var error) -> onErr.apply(error);
    };
  }

  /**
   * Reads the value, or builds one from the error.
   *
   * @param fallback builds the value; not called on a success
   * @return the value
   */
  default T getOrElse(Function<? super E, ? extends T> fallback) {
    Objects.requireNonNull(fallback, "fallback");
    return switch (this) {
      case Ok<T, E>(var value) -> value;
      case Err<T, E>(var error) -> fallback.apply(error);
    };
  }

  /**
   * Keeps the value and <em>discards the error</em>.
   *
   * @return the value, or an empty optional on a failure
   */
  default Optional<T> toOptional() {
    return switch (this) {
      case Ok<T, E>(var value) -> Optional.of(value);
      case Err<T, E> failure -> Optional.empty();
    };
  }

  // Returns the expected exception, or throws what must not be captured.
  private static <X extends Exception> X captured(Class<X> expected, Exception thrown) {
    if (expected.isInstance(thrown)) {
      if (thrown instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      return expected.cast(thrown);
    }
    if (thrown instanceof RuntimeException unchecked) {
      throw unchecked;
    }
    // Reachable only when a checked exception is thrown without being declared.
    throw new IllegalStateException("undeclared checked exception", thrown);
  }

  // A result is immutable, so reading it at a wider type is safe.
  @SuppressWarnings("unchecked")
  private static <T, E> Result<T, E> narrow(Result<? extends T, ? extends E> result) {
    return (Result<T, E>) Objects.requireNonNull(result, "result");
  }
}
