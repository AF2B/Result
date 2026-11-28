package io.github.af2b.result;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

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
 * <p>Values and errors are never {@code null}. Results are immutable.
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
   * An action that may throw.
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
   */
  static <T, X extends Exception> Result<T, X> attempt(
      Class<X> expected, Attempt<? extends T, ? extends X> action) {
    Objects.requireNonNull(expected, "expected");
    Objects.requireNonNull(action, "action");
    try {
      return new Ok<>(action.run());
    } catch (Exception thrown) {
      if (expected.isInstance(thrown)) {
        if (thrown instanceof InterruptedException) {
          Thread.currentThread().interrupt();
        }
        return new Err<>(expected.cast(thrown));
      }
      if (thrown instanceof RuntimeException unchecked) {
        throw unchecked;
      }
      // Reachable only when a checked exception is thrown without being declared.
      throw new IllegalStateException("undeclared checked exception", thrown);
    }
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

  // A result is immutable, so reading it at a wider type is safe.
  @SuppressWarnings("unchecked")
  private static <T, E> Result<T, E> narrow(Result<? extends T, ? extends E> result) {
    return (Result<T, E>) Objects.requireNonNull(result, "result");
  }
}
