package io.github.af2b.result;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;

/**
 * Many results split by case, each side in its original order.
 *
 * @param values the values of the successes
 * @param errors the errors of the failures
 * @param <T> type of the values
 * @param <E> type of the errors
 * @since 1
 */
public record Partition<T, E>(List<T> values, List<E> errors) implements Serializable {

  /** Copies both lists. */
  public Partition {
    values = List.copyOf(Objects.requireNonNull(values, "values"));
    errors = List.copyOf(Objects.requireNonNull(errors, "errors"));
  }
}
