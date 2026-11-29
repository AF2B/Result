package io.github.af2b.result.jqwik;

import io.github.af2b.result.NonEmptyList;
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
}
