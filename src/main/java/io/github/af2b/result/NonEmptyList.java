package io.github.af2b.result;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * An immutable list with at least one element.
 *
 * @param head the first element
 * @param tail the other elements, possibly none
 * @param <T> type of the elements
 */
public record NonEmptyList<T>(T head, List<T> tail) {

  private static final int HEAD_SIZE = 1;

  /** Rejects {@code null} elements and copies the tail. */
  public NonEmptyList {
    Objects.requireNonNull(head, "head");
    tail = List.copyOf(tail);
  }

  /**
   * Builds a list of one element.
   *
   * @param head the element
   * @param <T> type of the element
   * @return the list
   */
  public static <T> NonEmptyList<T> of(T head) {
    return new NonEmptyList<>(head, List.of());
  }

  /**
   * Builds a list from one that may be empty.
   *
   * @param items the elements
   * @param <T> type of the elements
   * @return the list, or an empty optional when there is no element
   */
  public static <T> Optional<NonEmptyList<T>> from(List<? extends T> items) {
    return items.stream()
        .findFirst()
        .map(first ->
            new NonEmptyList<T>(first, List.copyOf(items.stream().skip(HEAD_SIZE).toList())));
  }

  /**
   * Reads every element.
   *
   * @return the elements, head first, in an unmodifiable list
   */
  public List<T> toList() {
    var items = new ArrayList<T>(HEAD_SIZE + tail.size());
    items.add(head);
    items.addAll(tail);
    return List.copyOf(items);
  }
}
