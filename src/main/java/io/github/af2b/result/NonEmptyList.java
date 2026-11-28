package io.github.af2b.result;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * An immutable list with at least one element.
 *
 * @param head the first element
 * @param tail the other elements, possibly none
 * @param <T> type of the elements
 */
public record NonEmptyList<T>(T head, List<T> tail) implements Iterable<T> {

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
   * Counts the elements.
   *
   * @return the number of elements, at least one
   */
  public int size() {
    return HEAD_SIZE + tail.size();
  }

  /**
   * Transforms every element.
   *
   * @param mapper transforms one element
   * @param <U> type of the new elements
   * @return the transformed elements, in the same order
   * @throws NullPointerException if the mapper returns {@code null}
   */
  public <U> NonEmptyList<U> map(Function<? super T, ? extends U> mapper) {
    Objects.requireNonNull(mapper, "mapper");
    return new NonEmptyList<>(
        mapper.apply(head), tail.stream().<U>map(element -> mapper.apply(element)).toList());
  }

  /**
   * Appends another list.
   *
   * @param other the elements to append
   * @return this list followed by the other
   */
  public NonEmptyList<T> concat(NonEmptyList<? extends T> other) {
    Objects.requireNonNull(other, "other");
    var rest = new ArrayList<T>(tail.size() + other.size());
    rest.addAll(tail);
    rest.addAll(other.toList());
    return new NonEmptyList<>(head, rest);
  }

  /**
   * Reads every element.
   *
   * @return the elements, head first, in an unmodifiable list
   */
  public List<T> toList() {
    var items = new ArrayList<T>(size());
    items.add(head);
    items.addAll(tail);
    return List.copyOf(items);
  }

  /**
   * Iterates over the elements, head first. The iterator does not support removal.
   *
   * @return the iterator
   */
  @Override
  public Iterator<T> iterator() {
    return toList().iterator();
  }
}
