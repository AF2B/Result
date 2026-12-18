package io.github.af2b.result;

import com.google.errorprone.annotations.CanIgnoreReturnValue;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Outcome of an operation that may fail in an expected way: either an {@link Ok} with a value or an
 * {@link Err} with an error.
 *
 * <p>The interface is sealed, so a {@code switch} that covers both cases needs no {@code default},
 * and the compiler rejects one that forgets a case:
 *
 * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=switch}
 *
 * <p>Values and errors are never {@code null}: use {@link Unit} for a success without a value.
 * Results are immutable, and serializable when their value or error is.
 *
 * @param <T> type of the value
 * @param <E> type of the error
 * @since 1
 */
public sealed interface Result<T, E> extends Serializable {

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
    return traverseUntilError(items.iterator(), transform);
  }

  /**
   * Like {@link #traverse(Iterable, Function)}, for a stream. The items after the first error are
   * never read, so the stream may be infinite.
   *
   * @param items the items
   * @param transform the fallible function
   * @param <A> type of the items
   * @param <B> type of the produced values
   * @param <E> type of the error
   * @return every value in an unmodifiable list, or the first error
   */
  static <A, B, E> Result<List<B>, E> traverse(
      Stream<? extends A> items,
      Function<? super A, ? extends Result<? extends B, ? extends E>> transform) {
    Objects.requireNonNull(items, "items");
    return traverseUntilError(items.iterator(), transform);
  }

  /**
   * Like {@link #sequence(Iterable)}, for a stream. The results after the first error are never
   * read.
   *
   * @param results the results
   * @param <T> type of the values
   * @param <E> type of the error
   * @return every value in an unmodifiable list, or the first error
   */
  static <T, E> Result<List<T>, E> sequence(
      Stream<? extends Result<? extends T, ? extends E>> results) {
    return traverse(results, result -> result);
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
    return traverseKeepingErrors(items.iterator(), transform);
  }

  /**
   * Like {@link #traverseAll(Iterable, Function)}, for a stream. Every item is read, so the stream
   * must be finite.
   *
   * @param items the items
   * @param transform the fallible function
   * @param <A> type of the items
   * @param <B> type of the produced values
   * @param <E> type of the errors
   * @return every value when all succeed, otherwise every error in order
   * @since 9
   */
  static <A, B, E> Result<List<B>, NonEmptyList<E>> traverseAll(
      Stream<? extends A> items,
      Function<? super A, ? extends Result<? extends B, ? extends E>> transform) {
    Objects.requireNonNull(items, "items");
    return traverseKeepingErrors(items.iterator(), transform);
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
   * Like {@link #sequenceAll(Iterable)}, for a stream. Every result is read, so the stream must be
   * finite.
   *
   * @param results the results
   * @param <T> type of the values
   * @param <E> type of the errors
   * @return every value when all succeed, otherwise every error in order
   * @since 9
   */
  static <T, E> Result<List<T>, NonEmptyList<E>> sequenceAll(
      Stream<? extends Result<? extends T, ? extends E>> results) {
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
    return join(lift(first), lift(second), combiner);
  }

  /**
   * Combines three independent results and keeps every error, in argument order.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <R> type of the combined value
   * @param <E> type of the errors
   * @return the combined value, or every error
   * @throws NullPointerException if the combiner returns {@code null}
   */
  static <A, B, C, R, E> Result<R, NonEmptyList<E>> zipAll(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Function3<? super A, ? super B, ? super C, ? extends R> combiner) {
    Objects.requireNonNull(combiner, "combiner");
    return join(
        join(lift(first), lift(second), Pair<A, B>::new),
        lift(third),
        (ab, c) -> combiner.apply(ab.first(), ab.second(), c));
  }

  /**
   * Combines four independent results and keeps every error, in argument order.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param fourth the fourth result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <D> type of the fourth value
   * @param <R> type of the combined value
   * @param <E> type of the errors
   * @return the combined value, or every error
   * @throws NullPointerException if the combiner returns {@code null}
   */
  static <A, B, C, D, R, E> Result<R, NonEmptyList<E>> zipAll(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Result<? extends D, ? extends E> fourth,
      Function4<? super A, ? super B, ? super C, ? super D, ? extends R> combiner) {
    Objects.requireNonNull(combiner, "combiner");
    return join(
        join(lift(first), lift(second), Pair<A, B>::new),
        join(lift(third), lift(fourth), Pair<C, D>::new),
        (ab, cd) -> combiner.apply(ab.first(), ab.second(), cd.first(), cd.second()));
  }

  /**
   * Combines five independent results and keeps every error, in argument order.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param fourth the fourth result
   * @param fifth the fifth result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <D> type of the fourth value
   * @param <F> type of the fifth value
   * @param <R> type of the combined value
   * @param <E> type of the errors
   * @return the combined value, or every error
   * @throws NullPointerException if the combiner returns {@code null}
   */
  static <A, B, C, D, F, R, E> Result<R, NonEmptyList<E>> zipAll(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Result<? extends D, ? extends E> fourth,
      Result<? extends F, ? extends E> fifth,
      Function5<? super A, ? super B, ? super C, ? super D, ? super F, ? extends R> combiner) {
    Objects.requireNonNull(combiner, "combiner");
    return join(
        join(lift(first), lift(second), Pair<A, B>::new),
        join(
            join(lift(third), lift(fourth), Pair<C, D>::new),
            lift(fifth),
            Pair<Pair<C, D>, F>::new),
        (ab, cde) ->
            combiner.apply(
                ab.first(), ab.second(), cde.first().first(), cde.first().second(), cde.second()));
  }

  /**
   * Combines six independent results and keeps every error, in argument order.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param fourth the fourth result
   * @param fifth the fifth result
   * @param sixth the sixth result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <D> type of the fourth value
   * @param <F> type of the fifth value
   * @param <G> type of the sixth value
   * @param <R> type of the combined value
   * @param <E> type of the errors
   * @return the combined value, or every error
   * @throws NullPointerException if the combiner returns {@code null}
   * @since 4
   */
  static <A, B, C, D, F, G, R, E> Result<R, NonEmptyList<E>> zipAll(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Result<? extends D, ? extends E> fourth,
      Result<? extends F, ? extends E> fifth,
      Result<? extends G, ? extends E> sixth,
      Function6<? super A, ? super B, ? super C, ? super D, ? super F, ? super G, ? extends R>
          combiner) {
    Objects.requireNonNull(combiner, "combiner");
    return join(
        join(
            join(lift(first), lift(second), Pair<A, B>::new),
            join(lift(third), lift(fourth), Pair<C, D>::new),
            Pair<Pair<A, B>, Pair<C, D>>::new),
        join(lift(fifth), lift(sixth), Pair<F, G>::new),
        (abcd, fg) ->
            combiner.apply(
                abcd.first().first(),
                abcd.first().second(),
                abcd.second().first(),
                abcd.second().second(),
                fg.first(),
                fg.second()));
  }

  /**
   * Combines seven independent results and keeps every error, in argument order.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param fourth the fourth result
   * @param fifth the fifth result
   * @param sixth the sixth result
   * @param seventh the seventh result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <D> type of the fourth value
   * @param <F> type of the fifth value
   * @param <G> type of the sixth value
   * @param <H> type of the seventh value
   * @param <R> type of the combined value
   * @param <E> type of the errors
   * @return the combined value, or every error
   * @throws NullPointerException if the combiner returns {@code null}
   * @since 4
   */
  static <A, B, C, D, F, G, H, R, E> Result<R, NonEmptyList<E>> zipAll(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Result<? extends D, ? extends E> fourth,
      Result<? extends F, ? extends E> fifth,
      Result<? extends G, ? extends E> sixth,
      Result<? extends H, ? extends E> seventh,
      Function7<
              ? super A,
              ? super B,
              ? super C,
              ? super D,
              ? super F,
              ? super G,
              ? super H,
              ? extends R>
          combiner) {
    Objects.requireNonNull(combiner, "combiner");
    return join(
        join(
            join(lift(first), lift(second), Pair<A, B>::new),
            join(lift(third), lift(fourth), Pair<C, D>::new),
            Pair<Pair<A, B>, Pair<C, D>>::new),
        join(
            join(lift(fifth), lift(sixth), Pair<F, G>::new),
            lift(seventh),
            Pair<Pair<F, G>, H>::new),
        (abcd, fgh) ->
            combiner.apply(
                abcd.first().first(),
                abcd.first().second(),
                abcd.second().first(),
                abcd.second().second(),
                fgh.first().first(),
                fgh.first().second(),
                fgh.second()));
  }

  /**
   * Combines eight independent results and keeps every error, in argument order.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param fourth the fourth result
   * @param fifth the fifth result
   * @param sixth the sixth result
   * @param seventh the seventh result
   * @param eighth the eighth result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <D> type of the fourth value
   * @param <F> type of the fifth value
   * @param <G> type of the sixth value
   * @param <H> type of the seventh value
   * @param <I> type of the eighth value
   * @param <R> type of the combined value
   * @param <E> type of the errors
   * @return the combined value, or every error
   * @throws NullPointerException if the combiner returns {@code null}
   * @since 4
   */
  static <A, B, C, D, F, G, H, I, R, E> Result<R, NonEmptyList<E>> zipAll(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Result<? extends D, ? extends E> fourth,
      Result<? extends F, ? extends E> fifth,
      Result<? extends G, ? extends E> sixth,
      Result<? extends H, ? extends E> seventh,
      Result<? extends I, ? extends E> eighth,
      Function8<
              ? super A,
              ? super B,
              ? super C,
              ? super D,
              ? super F,
              ? super G,
              ? super H,
              ? super I,
              ? extends R>
          combiner) {
    Objects.requireNonNull(combiner, "combiner");
    return join(
        join(
            join(lift(first), lift(second), Pair<A, B>::new),
            join(lift(third), lift(fourth), Pair<C, D>::new),
            Pair<Pair<A, B>, Pair<C, D>>::new),
        join(
            join(lift(fifth), lift(sixth), Pair<F, G>::new),
            join(lift(seventh), lift(eighth), Pair<H, I>::new),
            Pair<Pair<F, G>, Pair<H, I>>::new),
        (abcd, fghi) ->
            combiner.apply(
                abcd.first().first(),
                abcd.first().second(),
                abcd.second().first(),
                abcd.second().second(),
                fghi.first().first(),
                fghi.first().second(),
                fghi.second().first(),
                fghi.second().second()));
  }

  /**
   * Combines three results, stopping at the first error in argument order. To keep every error, use
   * {@link #zipAll}.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <R> type of the combined value
   * @param <E> type of the error
   * @return the combined value, or the first error
   * @throws NullPointerException if an argument is {@code null}, or if the combiner returns {@code
   *     null}
   * @since 6
   */
  static <A, B, C, R, E> Result<R, E> zip(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Function3<? super A, ? super B, ? super C, ? extends R> combiner) {
    Objects.requireNonNull(combiner, "combiner");
    Result<A, E> firstResult = narrow(first);
    Result<B, E> secondResult = narrow(second);
    Result<C, E> thirdResult = narrow(third);
    return firstResult.flatMap(firstValue ->
        secondResult.flatMap(secondValue ->
            thirdResult.map(thirdValue -> combiner.apply(firstValue, secondValue, thirdValue))));
  }

  /**
   * Combines four results, stopping at the first error in argument order. To keep every error, use
   * {@link #zipAll}.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param fourth the fourth result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <D> type of the fourth value
   * @param <R> type of the combined value
   * @param <E> type of the error
   * @return the combined value, or the first error
   * @throws NullPointerException if an argument is {@code null}, or if the combiner returns {@code
   *     null}
   * @since 6
   */
  static <A, B, C, D, R, E> Result<R, E> zip(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Result<? extends D, ? extends E> fourth,
      Function4<? super A, ? super B, ? super C, ? super D, ? extends R> combiner) {
    Objects.requireNonNull(combiner, "combiner");
    Result<A, E> firstResult = narrow(first);
    Result<B, E> secondResult = narrow(second);
    Result<C, E> thirdResult = narrow(third);
    Result<D, E> fourthResult = narrow(fourth);
    return firstResult.flatMap(firstValue ->
        secondResult.flatMap(secondValue ->
            thirdResult.flatMap(thirdValue ->
                fourthResult.map(fourthValue ->
                    combiner.apply(firstValue, secondValue, thirdValue, fourthValue)))));
  }

  /**
   * Combines five results, stopping at the first error in argument order. To keep every error, use
   * {@link #zipAll}.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param fourth the fourth result
   * @param fifth the fifth result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <D> type of the fourth value
   * @param <F> type of the fifth value
   * @param <R> type of the combined value
   * @param <E> type of the error
   * @return the combined value, or the first error
   * @throws NullPointerException if an argument is {@code null}, or if the combiner returns {@code
   *     null}
   * @since 6
   */
  static <A, B, C, D, F, R, E> Result<R, E> zip(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Result<? extends D, ? extends E> fourth,
      Result<? extends F, ? extends E> fifth,
      Function5<? super A, ? super B, ? super C, ? super D, ? super F, ? extends R> combiner) {
    Objects.requireNonNull(combiner, "combiner");
    Result<A, E> firstResult = narrow(first);
    Result<B, E> secondResult = narrow(second);
    Result<C, E> thirdResult = narrow(third);
    Result<D, E> fourthResult = narrow(fourth);
    Result<F, E> fifthResult = narrow(fifth);
    return firstResult.flatMap(firstValue ->
        secondResult.flatMap(secondValue ->
            thirdResult.flatMap(thirdValue ->
                fourthResult.flatMap(fourthValue ->
                    fifthResult.map(fifthValue ->
                        combiner.apply(
                            firstValue, secondValue, thirdValue, fourthValue, fifthValue))))));
  }

  /**
   * Combines six results, stopping at the first error in argument order. To keep every error, use
   * {@link #zipAll}.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param fourth the fourth result
   * @param fifth the fifth result
   * @param sixth the sixth result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <D> type of the fourth value
   * @param <F> type of the fifth value
   * @param <G> type of the sixth value
   * @param <R> type of the combined value
   * @param <E> type of the error
   * @return the combined value, or the first error
   * @throws NullPointerException if an argument is {@code null}, or if the combiner returns {@code
   *     null}
   * @since 6
   */
  static <A, B, C, D, F, G, R, E> Result<R, E> zip(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Result<? extends D, ? extends E> fourth,
      Result<? extends F, ? extends E> fifth,
      Result<? extends G, ? extends E> sixth,
      Function6<? super A, ? super B, ? super C, ? super D, ? super F, ? super G, ? extends R>
          combiner) {
    Objects.requireNonNull(combiner, "combiner");
    Result<A, E> firstResult = narrow(first);
    Result<B, E> secondResult = narrow(second);
    Result<C, E> thirdResult = narrow(third);
    Result<D, E> fourthResult = narrow(fourth);
    Result<F, E> fifthResult = narrow(fifth);
    Result<G, E> sixthResult = narrow(sixth);
    return firstResult.flatMap(firstValue ->
        secondResult.flatMap(secondValue ->
            thirdResult.flatMap(thirdValue ->
                fourthResult.flatMap(fourthValue ->
                    fifthResult.flatMap(fifthValue ->
                        sixthResult.map(sixthValue ->
                            combiner.apply(
                                firstValue,
                                secondValue,
                                thirdValue,
                                fourthValue,
                                fifthValue,
                                sixthValue)))))));
  }

  /**
   * Combines seven results, stopping at the first error in argument order. To keep every error, use
   * {@link #zipAll}.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param fourth the fourth result
   * @param fifth the fifth result
   * @param sixth the sixth result
   * @param seventh the seventh result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <D> type of the fourth value
   * @param <F> type of the fifth value
   * @param <G> type of the sixth value
   * @param <H> type of the seventh value
   * @param <R> type of the combined value
   * @param <E> type of the error
   * @return the combined value, or the first error
   * @throws NullPointerException if an argument is {@code null}, or if the combiner returns {@code
   *     null}
   * @since 6
   */
  static <A, B, C, D, F, G, H, R, E> Result<R, E> zip(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Result<? extends D, ? extends E> fourth,
      Result<? extends F, ? extends E> fifth,
      Result<? extends G, ? extends E> sixth,
      Result<? extends H, ? extends E> seventh,
      Function7<
              ? super A,
              ? super B,
              ? super C,
              ? super D,
              ? super F,
              ? super G,
              ? super H,
              ? extends R>
          combiner) {
    Objects.requireNonNull(combiner, "combiner");
    Result<A, E> firstResult = narrow(first);
    Result<B, E> secondResult = narrow(second);
    Result<C, E> thirdResult = narrow(third);
    Result<D, E> fourthResult = narrow(fourth);
    Result<F, E> fifthResult = narrow(fifth);
    Result<G, E> sixthResult = narrow(sixth);
    Result<H, E> seventhResult = narrow(seventh);
    return firstResult.flatMap(firstValue ->
        secondResult.flatMap(secondValue ->
            thirdResult.flatMap(thirdValue ->
                fourthResult.flatMap(fourthValue ->
                    fifthResult.flatMap(fifthValue ->
                        sixthResult.flatMap(sixthValue ->
                            seventhResult.map(seventhValue ->
                                combiner.apply(
                                    firstValue,
                                    secondValue,
                                    thirdValue,
                                    fourthValue,
                                    fifthValue,
                                    sixthValue,
                                    seventhValue))))))));
  }

  /**
   * Combines eight results, stopping at the first error in argument order. To keep every error, use
   * {@link #zipAll}.
   *
   * @param first the first result
   * @param second the second result
   * @param third the third result
   * @param fourth the fourth result
   * @param fifth the fifth result
   * @param sixth the sixth result
   * @param seventh the seventh result
   * @param eighth the eighth result
   * @param combiner combines the values; called only when all succeed
   * @param <A> type of the first value
   * @param <B> type of the second value
   * @param <C> type of the third value
   * @param <D> type of the fourth value
   * @param <F> type of the fifth value
   * @param <G> type of the sixth value
   * @param <H> type of the seventh value
   * @param <I> type of the eighth value
   * @param <R> type of the combined value
   * @param <E> type of the error
   * @return the combined value, or the first error
   * @throws NullPointerException if an argument is {@code null}, or if the combiner returns {@code
   *     null}
   * @since 6
   */
  static <A, B, C, D, F, G, H, I, R, E> Result<R, E> zip(
      Result<? extends A, ? extends E> first,
      Result<? extends B, ? extends E> second,
      Result<? extends C, ? extends E> third,
      Result<? extends D, ? extends E> fourth,
      Result<? extends F, ? extends E> fifth,
      Result<? extends G, ? extends E> sixth,
      Result<? extends H, ? extends E> seventh,
      Result<? extends I, ? extends E> eighth,
      Function8<
              ? super A,
              ? super B,
              ? super C,
              ? super D,
              ? super F,
              ? super G,
              ? super H,
              ? super I,
              ? extends R>
          combiner) {
    Objects.requireNonNull(combiner, "combiner");
    Result<A, E> firstResult = narrow(first);
    Result<B, E> secondResult = narrow(second);
    Result<C, E> thirdResult = narrow(third);
    Result<D, E> fourthResult = narrow(fourth);
    Result<F, E> fifthResult = narrow(fifth);
    Result<G, E> sixthResult = narrow(sixth);
    Result<H, E> seventhResult = narrow(seventh);
    Result<I, E> eighthResult = narrow(eighth);
    return firstResult.flatMap(firstValue ->
        secondResult.flatMap(secondValue ->
            thirdResult.flatMap(thirdValue ->
                fourthResult.flatMap(fourthValue ->
                    fifthResult.flatMap(fifthValue ->
                        sixthResult.flatMap(sixthValue ->
                            seventhResult.flatMap(seventhValue ->
                                eighthResult.map(eighthValue ->
                                    combiner.apply(
                                        firstValue,
                                        secondValue,
                                        thirdValue,
                                        fourthValue,
                                        fifthValue,
                                        sixthValue,
                                        seventhValue,
                                        eighthValue)))))))));
  }

  /**
   * Waits for every stage and turns their results into one, giving the first error in the order of
   * the stages. Every stage runs to the end: an error does not cancel the others.
   *
   * @param stages the stages
   * @param <T> type of the values
   * @param <E> type of the error
   * @return a stage that completes with every value in an unmodifiable list, or the first error; it
   *     fails when a stage fails or completes with {@code null}
   * @since 4
   */
  static <T, E> CompletionStage<Result<List<T>, E>> sequenceAsync(
      Iterable<? extends CompletionStage<? extends Result<? extends T, ? extends E>>> stages) {
    return Result.<Result<? extends T, ? extends E>>awaited(stages)
        .thenApply(results -> Result.<T, E>sequence(results));
  }

  /**
   * Waits for every stage and turns their results into one, keeping every error in the order of the
   * stages.
   *
   * @param stages the stages
   * @param <T> type of the values
   * @param <E> type of the errors
   * @return a stage that completes with every value when all succeed, otherwise with every error;
   *     it fails when a stage fails or completes with {@code null}
   * @since 4
   */
  static <T, E> CompletionStage<Result<List<T>, NonEmptyList<E>>> sequenceAllAsync(
      Iterable<? extends CompletionStage<? extends Result<? extends T, ? extends E>>> stages) {
    return Result.<Result<? extends T, ? extends E>>awaited(stages)
        .thenApply(results -> Result.<T, E>sequenceAll(results));
  }

  /**
   * Starts an asynchronous, fallible step for every item, then waits for all of them as {@link
   * #sequenceAsync} does. Every step is started before any is awaited, so the steps run
   * concurrently when the function hands them to an executor.
   *
   * @param items the items
   * @param transform starts the step of one item
   * @param <A> type of the items
   * @param <B> type of the produced values
   * @param <E> type of the error
   * @return a stage that completes with every value in an unmodifiable list, or the first error in
   *     the order of the items
   * @throws NullPointerException if the function returns {@code null} instead of a stage; the
   *     stages started before are cancelled, as they are when the function throws
   * @since 4
   */
  static <A, B, E> CompletionStage<Result<List<B>, E>> traverseAsync(
      Iterable<? extends A> items,
      Function<? super A, ? extends CompletionStage<? extends Result<? extends B, ? extends E>>>
          transform) {
    return sequenceAsync(started(items, transform));
  }

  /**
   * Starts an asynchronous, fallible step for every item, then waits for all of them as {@link
   * #sequenceAllAsync} does, keeping every error. Every step is started before any is awaited, as
   * with {@link #traverseAsync}.
   *
   * @param items the items
   * @param transform starts the step of one item
   * @param <A> type of the items
   * @param <B> type of the produced values
   * @param <E> type of the errors
   * @return a stage that completes with every value in an unmodifiable list, or every error in the
   *     order of the items; it fails when a stage fails or completes with {@code null}
   * @throws NullPointerException if the function returns {@code null} instead of a stage; the
   *     stages started before are cancelled, as they are when the function throws
   * @since 9
   */
  static <A, B, E> CompletionStage<Result<List<B>, NonEmptyList<E>>> traverseAllAsync(
      Iterable<? extends A> items,
      Function<? super A, ? extends CompletionStage<? extends Result<? extends B, ? extends E>>>
          transform) {
    return sequenceAllAsync(started(items, transform));
  }

  /**
   * Turns a value that may be {@code null} into a result, which is the bridge to code that reports
   * absence with {@code null}.
   *
   * @param value the value, possibly {@code null}
   * @param onNull builds the error, called only when the value is {@code null}
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the value as an {@link Ok}, or the error as an {@link Err}
   * @since 4
   */
  // The annotation is optional at run time, so its module is not re-exported.
  @SuppressWarnings("exports")
  static <T, E> Result<T, E> ofNullable(@Nullable T value, Supplier<? extends E> onNull) {
    Objects.requireNonNull(onNull, "onNull");
    return value == null ? new Err<>(onNull.get()) : new Ok<>(value);
  }

  /**
   * Removes one level of nesting: the inner result of a success, or the outer error.
   *
   * @param nested the nested result
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the inner result, or the outer error
   * @since 4
   */
  static <T, E> Result<T, E> flatten(
      Result<? extends Result<? extends T, ? extends E>, ? extends E> nested) {
    return Result.<Result<? extends T, ? extends E>, E>narrow(nested).flatMap(inner -> inner);
  }

  /**
   * Waits for a stage in the same terms as {@link #attempt}: the expected exception becomes an
   * error, and any other failure keeps failing the returned stage. A {@code CompletionException} or
   * {@code ExecutionException} is unwrapped first.
   *
   * @param expected class of the exception that becomes an error, subclasses included
   * @param stage the stage
   * @param <T> type of the value
   * @param <X> type of the expected exception
   * @return a stage that completes with the result, or fails with an unexpected failure; it also
   *     fails when the stage completes with {@code null}
   */
  static <T, X extends Exception> CompletionStage<Result<T, X>> fromStage(
      Class<X> expected, CompletionStage<? extends T> stage) {
    Objects.requireNonNull(expected, "expected");
    Objects.requireNonNull(stage, "stage");
    return stage
        .<CompletionStage<Result<T, X>>>handle(
            (value, failure) -> Result.<T, X>settled(expected, value, failure))
        .thenCompose(Function.identity());
  }

  /**
   * Collects a stream of results, giving the first error in encounter order. The whole stream is
   * consumed: to stop at the first error, use {@link #sequence(Stream)}.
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
      case Err<T, E> failure -> withValueType(failure);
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
      case Ok<T, E> success -> withErrorType(success);
      case Err<T, E>(var error) -> new Err<>(mapper.apply(error));
    };
  }

  /**
   * Records what was running when the error happened, so the error says where it came from:
   *
   * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=context}
   *
   * <p>To add an outer step to a result that already has a context, use {@code mapError(error ->
   * error.within(step))}.
   *
   * @param step what was running, such as {@code "loading order 42"}
   * @return the same success, or the error with its first step
   * @since 7
   */
  default Result<T, ErrorContext<E>> context(String step) {
    Objects.requireNonNull(step, "step");
    return mapError(error -> ErrorContext.of(error, step));
  }

  /**
   * Records what was running when the error happened, building the description only on an error.
   *
   * @param step describes what was running; not called on a success
   * @return the same success, or the error with its first step
   * @throws NullPointerException if the description is {@code null}
   * @since 7
   */
  default Result<T, ErrorContext<E>> context(Supplier<String> step) {
    Objects.requireNonNull(step, "step");
    return mapError(error -> ErrorContext.of(error, step.get()));
  }

  /**
   * Transforms the error into a given, usually wider, type. It reads better than a type witness
   * when the mapper builds one case of a sealed error:
   *
   * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=mapErrorTo}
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
      case Ok<T, E> success -> withErrorType(success);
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
      case Err<T, E> failure -> withValueType(failure);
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
  // The annotation is optional at run time, so its module is not re-exported.
  @SuppressWarnings("exports")
  @CanIgnoreReturnValue
  default Result<T, E> peek(Consumer<? super T> observer) {
    Objects.requireNonNull(observer, "observer");
    if (this instanceof Ok<T, E>(var value)) {
      observer.accept(value);
    }
    return this;
  }

  /**
   * Observes the error, to log it for instance.
   *
   * @param observer receives the error; not called on a success
   * @return this result
   */
  // The annotation is optional at run time, so its module is not re-exported.
  @SuppressWarnings("exports")
  @CanIgnoreReturnValue
  default Result<T, E> peekError(Consumer<? super E> observer) {
    Objects.requireNonNull(observer, "observer");
    if (this instanceof Err<T, E>(var error)) {
      observer.accept(error);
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
      case Ok<T, E> success -> withErrorType(success);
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
   * Turns one case of the error into a success, and keeps the other cases. It suits a sealed error,
   * where only some cases have a fallback:
   *
   * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=recoverCase}
   *
   * @param errorCase class of the errors to recover from
   * @param recovery builds a value from such an error; not called on a success or another error
   * @param <C> type of the errors to recover from
   * @return the same success, a success built from an error of the case, or the same error
   * @throws NullPointerException if the recovery returns {@code null}
   * @since 9
   */
  default <C extends E> Result<T, E> recover(
      Class<C> errorCase, Function<? super C, ? extends T> recovery) {
    Objects.requireNonNull(errorCase, "errorCase");
    Objects.requireNonNull(recovery, "recovery");
    if (this instanceof Err<T, E>(var error) && errorCase.isInstance(error)) {
      return new Ok<>(recovery.apply(errorCase.cast(error)));
    }
    return this;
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
   * Reads the value, or throws an exception built from the error. This is the bridge back to code
   * that reports failure with exceptions.
   *
   * @param toException builds the exception; not called on a success
   * @param <X> type of the exception
   * @return the value
   * @throws X on a failure
   * @throws NullPointerException if the exception built is {@code null}
   */
  default <X extends Exception> T orElseThrow(Function<? super E, ? extends X> toException)
      throws X {
    Objects.requireNonNull(toException, "toException");
    return switch (this) {
      case Ok<T, E>(var value) -> value;
      case Err<T, E>(var error) ->
          throw Objects.requireNonNull(toException.apply(error), "exception");
    };
  }

  /**
   * Keeps the value and <em>discards the error</em>.
   *
   * @return the value, or an empty optional on a failure
   */
  default Optional<T> toOptional() {
    return fold(Optional::of, error -> Optional.empty());
  }

  /**
   * Keeps the value as a stream and <em>discards the error</em>, so that a stream of results can
   * drop its failures:
   *
   * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=stream}
   *
   * @return a stream of the value, or an empty stream on a failure
   * @since 3
   */
  default Stream<T> stream() {
    return fold(value -> Stream.of(value), error -> Stream.empty());
  }

  /**
   * Keeps the error and <em>discards the value</em>.
   *
   * @return the error, or an empty optional on a success
   * @since 4
   */
  default Optional<E> errorOptional() {
    return fold(value -> Optional.empty(), Optional::of);
  }

  /**
   * Tells whether this result is a success. A {@code switch} over the two cases is usually clearer:
   * this is for filters and conditions that need no value.
   *
   * @return {@code true} for an {@link Ok}
   * @since 4
   */
  default boolean isOk() {
    return this instanceof Ok<T, E>;
  }

  /**
   * Tells whether this result is a failure.
   *
   * @return {@code true} for an {@link Err}
   * @since 4
   */
  default boolean isErr() {
    return this instanceof Err<T, E>;
  }

  /**
   * Acts on the value, at the end of a chain. Unlike {@link #peek}, it returns nothing.
   *
   * @param action receives the value; not called on an error
   * @since 4
   */
  default void ifOk(Consumer<? super T> action) {
    Objects.requireNonNull(action, "action");
    ifOkOrElse(action, error -> {});
  }

  /**
   * Acts on the error, at the end of a chain.
   *
   * @param action receives the error; not called on a success
   * @since 4
   */
  default void ifErr(Consumer<? super E> action) {
    Objects.requireNonNull(action, "action");
    ifOkOrElse(value -> {}, action);
  }

  /**
   * Acts on whichever case this result holds, at the end of a chain.
   *
   * @param onOk receives the value
   * @param onErr receives the error
   * @since 4
   */
  default void ifOkOrElse(Consumer<? super T> onOk, Consumer<? super E> onErr) {
    Objects.requireNonNull(onOk, "onOk");
    Objects.requireNonNull(onErr, "onErr");
    switch (this) {
      case Ok<T, E>(var value) -> onOk.accept(value);
      case Err<T, E>(var error) -> onErr.accept(error);
    }
  }

  /**
   * Transforms the value or the error, whichever this result holds.
   *
   * @param onOk transforms the value
   * @param onErr transforms the error
   * @param <U> type of the new value
   * @param <F> type of the new error
   * @return the transformed success, or the transformed error
   * @throws NullPointerException if the chosen function returns {@code null}
   * @since 4
   */
  default <U, F> Result<U, F> mapBoth(
      Function<? super T, ? extends U> onOk, Function<? super E, ? extends F> onErr) {
    Objects.requireNonNull(onOk, "onOk");
    Objects.requireNonNull(onErr, "onErr");
    return switch (this) {
      case Ok<T, E>(var value) -> new Ok<>(onOk.apply(value));
      case Err<T, E>(var error) -> new Err<>(onErr.apply(error));
    };
  }

  /**
   * Swaps the two sides: a success becomes a failure holding the value, and a failure becomes a
   * success holding the error. It lets the methods written for values work on errors.
   *
   * @return the swapped result
   * @since 4
   */
  default Result<E, T> swap() {
    return switch (this) {
      case Ok<T, E>(var value) -> new Err<>(value);
      case Err<T, E>(var error) -> new Ok<>(error);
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

  // One pass, straight into the two sides: no list of the results, no partition.
  private static <A, B, E> Result<List<B>, NonEmptyList<E>> traverseKeepingErrors(
      Iterator<? extends A> items,
      Function<? super A, ? extends Result<? extends B, ? extends E>> transform) {
    Objects.requireNonNull(transform, "transform");
    var values = new ArrayList<B>();
    var errors = new ArrayList<E>();
    while (items.hasNext()) {
      switch (Result.<B, E>narrow(transform.apply(items.next()))) {
        case Ok<B, E>(var value) -> values.add(value);
        case Err<B, E>(var error) -> errors.add(error);
      }
    }
    if (errors.isEmpty()) {
      return new Ok<>(List.copyOf(values));
    }
    return new Err<>(NonEmptyList.fromNonEmpty(errors));
  }

  private static <A, B, E> Result<List<B>, E> traverseUntilError(
      Iterator<? extends A> items,
      Function<? super A, ? extends Result<? extends B, ? extends E>> transform) {
    Objects.requireNonNull(transform, "transform");
    var values = new ArrayList<B>();
    while (items.hasNext()) {
      Result<B, E> outcome = narrow(transform.apply(items.next()));
      switch (outcome) {
        case Ok<B, E>(var value) -> values.add(value);
        case Err<B, E>(var error) -> {
          return new Err<>(error);
        }
      }
    }
    return new Ok<>(List.copyOf(values));
  }

  // Settles a completed stage: a value, the expected exception, or an unexpected failure.
  private static <T, X extends Exception> CompletionStage<Result<T, X>> settled(
      Class<X> expected, @Nullable T value, @Nullable Throwable failure) {
    if (failure == null) {
      return CompletableFuture.completedFuture(new Ok<>(Objects.requireNonNull(value, "value")));
    }
    Throwable cause = unwrapped(failure);
    return expected.isInstance(cause)
        ? CompletableFuture.completedFuture(new Err<>(expected.cast(cause)))
        : CompletableFuture.failedFuture(cause);
  }

  // Starts the step of every item. The steps already started would run on unobserved when one
  // fails to start: they are cancelled before the failure goes on.
  private static <A, B, E>
      List<CompletionStage<? extends Result<? extends B, ? extends E>>> started(
          Iterable<? extends A> items,
          Function<? super A, ? extends CompletionStage<? extends Result<? extends B, ? extends E>>>
              transform) {
    Objects.requireNonNull(items, "items");
    Objects.requireNonNull(transform, "transform");
    var stages = new ArrayList<CompletionStage<? extends Result<? extends B, ? extends E>>>();
    try {
      for (A item : items) {
        stages.add(Objects.requireNonNull(transform.apply(item), "stage"));
      }
    } catch (RuntimeException failed) {
      ResultStages.cancelStarted(stages, failed);
      throw failed;
    }
    return stages;
  }

  // Waits for every stage in order. Each step runs after the previous one, so the list is never
  // written by two threads at once.
  private static <R> CompletionStage<List<R>> awaited(
      Iterable<? extends CompletionStage<? extends R>> stages) {
    Objects.requireNonNull(stages, "stages");
    CompletionStage<List<R>> all = CompletableFuture.completedFuture(new ArrayList<>());
    for (var stage : stages) {
      Objects.requireNonNull(stage, "stage");
      all =
          all.thenCombine(
              stage,
              (done, next) -> {
                done.add(next);
                return done;
              });
    }
    return all;
  }

  private static Throwable unwrapped(Throwable failure) {
    Throwable cause = failure.getCause();
    boolean wrapper =
        failure instanceof CompletionException || failure instanceof ExecutionException;
    return wrapper && cause != null ? cause : failure;
  }

  private static <T, E> Result<T, NonEmptyList<E>> lift(Result<? extends T, ? extends E> result) {
    return Result.<T, E>narrow(result).mapError(NonEmptyList::of);
  }

  // Keeps the errors of both sides, left first.
  private static <A, B, R, E> Result<R, NonEmptyList<E>> join(
      Result<A, NonEmptyList<E>> first,
      Result<B, NonEmptyList<E>> second,
      BiFunction<? super A, ? super B, ? extends R> combiner) {
    return switch (first) {
      case Ok<A, NonEmptyList<E>>(var left) -> second.map(right -> combiner.apply(left, right));
      case Err<A, NonEmptyList<E>>(var leftErrors) ->
          second.<Result<R, NonEmptyList<E>>>fold(
              right -> new Err<>(leftErrors),
              rightErrors -> new Err<>(leftErrors.concat(rightErrors)));
    };
  }

  // A failure holds no value, so it can stand for any value type.
  @SuppressWarnings("unchecked")
  private static <U, E> Result<U, E> withValueType(Err<?, E> failure) {
    return (Result<U, E>) failure;
  }

  // A success holds no error, so it can stand for any error type.
  @SuppressWarnings("unchecked")
  private static <T, F> Result<T, F> withErrorType(Ok<T, ?> success) {
    return (Result<T, F>) success;
  }

  // A result is immutable, so reading it at a wider type is safe.
  @SuppressWarnings("unchecked")
  private static <T, E> Result<T, E> narrow(Result<? extends T, ? extends E> result) {
    return (Result<T, E>) Objects.requireNonNull(result, "result");
  }
}
