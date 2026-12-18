package io.github.af2b.result;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * An immutable list with at least one element. It is serializable when its elements are.
 *
 * @param head the first element
 * @param tail the other elements, possibly none
 * @param <T> type of the elements
 * @since 1
 */
public record NonEmptyList<T>(T head, List<T> tail) implements Iterable<T>, Serializable {

  private static final int HEAD_SIZE = 1;

  /** Rejects {@code null} elements and copies the tail. */
  public NonEmptyList {
    Objects.requireNonNull(head, "head");
    tail = List.copyOf(Objects.requireNonNull(tail, "tail"));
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
   * Builds a list of the given elements, in order.
   *
   * @param head the first element
   * @param tail the other elements
   * @param <T> type of the elements
   * @return the list
   * @throws NullPointerException if an element or the array of the others is {@code null}
   * @since 8
   */
  @SafeVarargs
  public static <T> NonEmptyList<T> of(T head, T... tail) {
    // Read element by element: handing the array on would let it escape, which javac warns of.
    var others = new ArrayList<T>(tail.length);
    for (T element : tail) {
      others.add(element);
    }
    return new NonEmptyList<>(head, others);
  }

  /**
   * Builds a list from one that may be empty.
   *
   * @param items the elements
   * @param <T> type of the elements
   * @return the list, or an empty optional when there is no element
   */
  public static <T> Optional<NonEmptyList<T>> from(List<? extends T> items) {
    Objects.requireNonNull(items, "items");
    return items.isEmpty() ? Optional.empty() : Optional.of(fromNonEmpty(items));
  }

  /**
   * Collects a stream into a list, which is empty when the stream is.
   *
   * @param <T> type of the elements
   * @return the collector
   * @since 4
   */
  public static <T> Collector<T, ?, Optional<NonEmptyList<T>>> toNonEmptyList() {
    return Collectors.collectingAndThen(
        Collectors.<T>toList(), items -> NonEmptyList.<T>from(items));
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
   * Transforms every element into a list and joins the lists, in order. Every list has an element,
   * so the joined list has one too.
   *
   * @param mapper transforms one element
   * @param <U> type of the new elements
   * @return the joined lists
   * @throws NullPointerException if the mapper returns {@code null}
   * @since 4
   */
  public <U> NonEmptyList<U> flatMap(
      Function<? super T, ? extends NonEmptyList<? extends U>> mapper) {
    Objects.requireNonNull(mapper, "mapper");
    NonEmptyList<U> first = widened(mapper.apply(head));
    var rest = new ArrayList<U>(first.tail());
    for (T element : tail) {
      rest.addAll(Objects.requireNonNull(mapper.apply(element), "mapped").toList());
    }
    return new NonEmptyList<>(first.head(), rest);
  }

  /**
   * Keeps the elements that satisfy a condition. None may, so the result may be empty.
   *
   * @param predicate the condition
   * @return the kept elements, in order, or an empty optional when none is kept
   * @since 4
   */
  public Optional<NonEmptyList<T>> filter(Predicate<? super T> predicate) {
    Objects.requireNonNull(predicate, "predicate");
    return from(stream().filter(predicate).toList());
  }

  /**
   * Appends one element.
   *
   * @param element the element to append
   * @return this list followed by the element
   * @since 4
   */
  public NonEmptyList<T> append(T element) {
    Objects.requireNonNull(element, "element");
    var rest = new ArrayList<T>(tail.size() + HEAD_SIZE);
    rest.addAll(tail);
    rest.add(element);
    return new NonEmptyList<>(head, rest);
  }

  /**
   * Puts one element before the others, such as the newest error in front of the older ones.
   *
   * @param element the element to put first
   * @return the element followed by this list
   * @since 9
   */
  public NonEmptyList<T> prepend(T element) {
    Objects.requireNonNull(element, "element");
    var rest = new ArrayList<T>(tail.size() + HEAD_SIZE);
    rest.add(head);
    rest.addAll(tail);
    return new NonEmptyList<>(element, rest);
  }

  /**
   * Reads the last element. A list is never empty, so there is always one.
   *
   * @return the last element, which is the head when there is one element
   * @since 4
   */
  public T last() {
    return tail.isEmpty() ? head : tail.get(tail.size() - HEAD_SIZE);
  }

  /**
   * Reads the elements as a stream, head first.
   *
   * @return the sequential stream of the elements
   * @since 4
   */
  public Stream<T> stream() {
    return Stream.concat(Stream.of(head), tail.stream());
  }

  /**
   * Sorts the elements. The sort is stable: equal elements keep their order.
   *
   * @param comparator orders the elements
   * @return the sorted elements
   * @since 6
   */
  public NonEmptyList<T> sorted(Comparator<? super T> comparator) {
    Objects.requireNonNull(comparator, "comparator");
    return fromNonEmpty(stream().sorted(comparator).toList());
  }

  /**
   * Removes the repeated elements, by {@code equals}, keeping the first of each.
   *
   * @return the distinct elements, in the order of their first occurrence
   * @since 6
   */
  public NonEmptyList<T> distinct() {
    return fromNonEmpty(List.copyOf(new LinkedHashSet<>(toList())));
  }

  /**
   * Combines the elements of two lists pairwise, by position. Both lists have an element, so the
   * combined list has one too; it is as long as the shorter list.
   *
   * @param other the other elements
   * @param combiner combines the elements at one position
   * @param <U> type of the other elements
   * @param <R> type of the combined elements
   * @return the combined elements, in order; the combiner is called in that order too
   * @throws NullPointerException if the combiner returns {@code null}
   * @since 6
   */
  public <U, R> NonEmptyList<R> zip(
      NonEmptyList<? extends U> other, BiFunction<? super T, ? super U, ? extends R> combiner) {
    Objects.requireNonNull(other, "other");
    Objects.requireNonNull(combiner, "combiner");
    R first = combiner.apply(head, other.head());
    var length = Math.min(tail.size(), other.tail().size());
    var rest = new ArrayList<R>(length);
    for (var index = 0; index < length; index++) {
      rest.add(combiner.apply(tail.get(index), other.tail().get(index)));
    }
    return new NonEmptyList<>(first, rest);
  }

  /**
   * Groups the elements by a key. Every group has an element, so no group is empty.
   *
   * @param classifier gives the key of an element
   * @param <K> type of the keys
   * @return an unmodifiable map whose keys follow the order of their first element, and whose
   *     groups keep the order of the list
   * @throws NullPointerException if the classifier returns {@code null}
   * @since 6
   */
  public <K> Map<K, NonEmptyList<T>> groupBy(Function<? super T, ? extends K> classifier) {
    Objects.requireNonNull(classifier, "classifier");
    var groups = new LinkedHashMap<K, List<T>>();
    for (T element : this) {
      K key = Objects.requireNonNull(classifier.apply(element), "key");
      groups.computeIfAbsent(key, unused -> new ArrayList<>()).add(element);
    }
    var lists = new LinkedHashMap<K, NonEmptyList<T>>();
    groups.forEach((key, elements) -> lists.put(key, fromNonEmpty(elements)));
    return Collections.unmodifiableMap(lists);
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
   * Merges every element into one, from the head to the last. A list is never empty, so there is
   * always a result: no seed and no optional. It turns the errors kept by {@link Result#zipAll}
   * into one error:
   *
   * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=reduce}
   *
   * @param merge merges the elements read so far with the next one
   * @return the head when there is one element, otherwise the merge of all
   * @throws NullPointerException if the merge returns {@code null}
   * @since 3
   */
  public T reduce(BinaryOperator<T> merge) {
    Objects.requireNonNull(merge, "merge");
    T merged = head;
    for (T element : tail) {
      merged = Objects.requireNonNull(merge.apply(merged, element), "merged");
    }
    return merged;
  }

  /**
   * Reads the elements as a set, keeping the first of equal elements, by {@code equals}. The set is
   * never empty, as this list is not.
   *
   * @return the distinct elements, in the order of their first occurrence
   * @since 9
   */
  public NonEmptySet<T> toNonEmptySet() {
    return NonEmptySet.copyOf(this);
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
   * Iterates over the elements, head first, without copying them. The iterator does not support
   * removal.
   *
   * @return the iterator
   */
  @Override
  public Iterator<T> iterator() {
    return new Iterator<>() {
      private boolean headRead;
      private final Iterator<T> rest = tail.iterator();

      @Override
      public boolean hasNext() {
        return !headRead || rest.hasNext();
      }

      @Override
      public T next() {
        if (headRead) {
          return rest.next();
        }
        headRead = true;
        return head;
      }
    };
  }

  // Builds a list from elements that are known to include at least one.
  static <T> NonEmptyList<T> fromNonEmpty(List<? extends T> elements) {
    return new NonEmptyList<T>(
        elements.getFirst(), List.copyOf(elements.subList(HEAD_SIZE, elements.size())));
  }

  // A list is immutable, so reading it at a wider type is safe.
  @SuppressWarnings("unchecked")
  private static <U> NonEmptyList<U> widened(NonEmptyList<? extends U> list) {
    return (NonEmptyList<U>) Objects.requireNonNull(list, "mapped");
  }
}
