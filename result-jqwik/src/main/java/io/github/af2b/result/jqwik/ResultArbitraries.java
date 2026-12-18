package io.github.af2b.result.jqwik;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import io.github.af2b.result.Partition;
import io.github.af2b.result.Result;
import java.util.Objects;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;

/**
 * Builds arbitraries of results and of non-empty lists from the arbitraries of what they hold:
 *
 * {@snippet class=io.github.af2b.result.jqwik.snippets.JqwikSnippetsTest region=provide}
 *
 * @since 4
 */
public final class ResultArbitraries {

  private ResultArbitraries() {}

  /**
   * Generates successes and failures.
   *
   * @param values generates the values of the successes
   * @param errors generates the errors of the failures
   * @param <T> type of the values
   * @param <E> type of the errors
   * @return the arbitrary, which shrinks within the generated case
   */
  public static <T, E> Arbitrary<Result<T, E>> results(Arbitrary<T> values, Arbitrary<E> errors) {
    return Arbitraries.oneOf(oks(values), errs(errors));
  }

  /**
   * Generates successes only.
   *
   * @param values generates the values
   * @param <T> type of the values
   * @param <E> type of the errors
   * @return the arbitrary
   */
  public static <T, E> Arbitrary<Result<T, E>> oks(Arbitrary<T> values) {
    Objects.requireNonNull(values, "values");
    return values.map(value -> Result.<T, E>ok(value));
  }

  /**
   * Generates failures only.
   *
   * @param errors generates the errors
   * @param <T> type of the values
   * @param <E> type of the errors
   * @return the arbitrary
   */
  public static <T, E> Arbitrary<Result<T, E>> errs(Arbitrary<E> errors) {
    Objects.requireNonNull(errors, "errors");
    return errors.map(error -> Result.<T, E>err(error));
  }

  /**
   * Generates non-empty lists.
   *
   * @param elements generates the elements
   * @param <T> type of the elements
   * @return the arbitrary, which shrinks towards a single element
   */
  public static <T> Arbitrary<NonEmptyList<T>> nonEmptyLists(Arbitrary<T> elements) {
    Objects.requireNonNull(elements, "elements");
    return Combinators.combine(elements, elements.list()).as(NonEmptyList::new);
  }

  /**
   * Generates non-empty sets.
   *
   * @param elements generates the elements, at least one of them distinct
   * @param <T> type of the elements
   * @return the arbitrary, which shrinks towards a single element
   * @since 8
   */
  public static <T> Arbitrary<NonEmptySet<T>> nonEmptySets(Arbitrary<T> elements) {
    Objects.requireNonNull(elements, "elements");
    return elements.set().ofMinSize(1).map(set -> NonEmptySet.from(set).orElseThrow());
  }

  /**
   * Generates non-empty maps.
   *
   * @param keys generates the keys
   * @param values generates the values
   * @param <K> type of the keys
   * @param <V> type of the values
   * @return the arbitrary, which shrinks towards a single entry
   * @since 8
   */
  public static <K, V> Arbitrary<NonEmptyMap<K, V>> nonEmptyMaps(
      Arbitrary<K> keys, Arbitrary<V> values) {
    Objects.requireNonNull(keys, "keys");
    Objects.requireNonNull(values, "values");
    return Arbitraries.maps(keys, values)
        .ofMinSize(1)
        .map(map -> NonEmptyMap.from(map).orElseThrow());
  }

  /**
   * Generates error contexts: an error with the trail of steps that were running.
   *
   * @param errors generates the error inside the context
   * @param steps generates each step of the trail
   * @param <E> type of the error
   * @return the arbitrary, which shrinks towards a trail of a single step
   * @since 9
   */
  public static <E> Arbitrary<ErrorContext<E>> errorContexts(
      Arbitrary<E> errors, Arbitrary<String> steps) {
    Objects.requireNonNull(errors, "errors");
    Objects.requireNonNull(steps, "steps");
    return Combinators.combine(errors, nonEmptyLists(steps)).as(ErrorContext::new);
  }

  /**
   * Generates partitions: the values and the errors of a batch, either of them possibly empty.
   *
   * @param values generates the values
   * @param errors generates the errors
   * @param <T> type of the values
   * @param <E> type of the errors
   * @return the arbitrary, which shrinks towards an empty partition
   * @since 9
   */
  public static <T, E> Arbitrary<Partition<T, E>> partitions(
      Arbitrary<T> values, Arbitrary<E> errors) {
    Objects.requireNonNull(values, "values");
    Objects.requireNonNull(errors, "errors");
    return Combinators.combine(values.list(), errors.list()).as(Partition::new);
  }
}
