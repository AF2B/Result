package io.github.af2b.result;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * An immutable set with at least one element, in the order the elements were first added. It is
 * serializable when its elements are.
 *
 * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=nonEmptySet}
 *
 * @param <T> type of the elements
 * @since 7
 */
public final class NonEmptySet<T> implements Iterable<T>, Serializable {

  private static final long serialVersionUID = 1L;

  /**
   * The elements, never empty and none {@code null}, in order of addition. Never modified after
   * construction.
   *
   * @serial
   */
  private final LinkedHashSet<T> elements;

  // Only a LinkedHashSet keeps the order, which callers build on purpose.
  @SuppressWarnings("NonApiType")
  private NonEmptySet(LinkedHashSet<T> elements) {
    this.elements = elements;
  }

  /**
   * Builds a set of one element.
   *
   * @param element the element
   * @param <T> type of the element
   * @return the set
   */
  public static <T> NonEmptySet<T> of(T element) {
    var elements = new LinkedHashSet<T>();
    elements.add(Objects.requireNonNull(element, "element"));
    return new NonEmptySet<>(elements);
  }

  /**
   * Builds a set of the given elements, in order, keeping the first of equal elements.
   *
   * @param first the first element
   * @param rest the other elements
   * @param <T> type of the elements
   * @return the set
   * @throws NullPointerException if an element or the array of the others is {@code null}
   * @since 8
   */
  @SafeVarargs
  public static <T> NonEmptySet<T> of(T first, T... rest) {
    var elements = new LinkedHashSet<T>();
    elements.add(Objects.requireNonNull(first, "element"));
    for (T element : rest) {
      elements.add(Objects.requireNonNull(element, "element"));
    }
    return new NonEmptySet<>(elements);
  }

  /**
   * Builds a set from a collection that may be empty, keeping the first of equal elements.
   *
   * @param items the elements, none {@code null}
   * @param <T> type of the elements
   * @return the set, or an empty optional when there is no element
   * @throws NullPointerException if the collection or an element is {@code null}
   */
  public static <T> Optional<NonEmptySet<T>> from(Collection<? extends T> items) {
    Objects.requireNonNull(items, "items");
    var elements = new LinkedHashSet<T>(items.size());
    for (T item : items) {
      elements.add(Objects.requireNonNull(item, "element"));
    }
    return elements.isEmpty() ? Optional.empty() : Optional.of(new NonEmptySet<>(elements));
  }

  // The elements of a list, which has at least one: the set needs no check.
  static <T> NonEmptySet<T> copyOf(NonEmptyList<T> list) {
    return new NonEmptySet<>(new LinkedHashSet<>(list.toList()));
  }

  /**
   * Collects a stream into a set, which is empty when the stream is.
   *
   * @param <T> type of the elements
   * @return the collector
   */
  public static <T> Collector<T, ?, Optional<NonEmptySet<T>>> toNonEmptySet() {
    return Collectors.collectingAndThen(Collectors.<T>toList(), NonEmptySet::from);
  }

  /**
   * Counts the elements.
   *
   * @return the number of elements, at least one
   */
  public int size() {
    return elements.size();
  }

  /**
   * Tells whether the set holds an element.
   *
   * @param element the element to look for
   * @return {@code true} when an equal element is in the set
   */
  public boolean contains(Object element) {
    return elements.contains(element);
  }

  /**
   * Reads the element that was added first.
   *
   * @return the first element
   */
  public T first() {
    return elements.iterator().next();
  }

  /**
   * Transforms every element; elements that become equal are kept once.
   *
   * @param mapper transforms an element; never returns {@code null}
   * @param <U> type of the new elements
   * @return the set of the new elements
   */
  public <U> NonEmptySet<U> map(Function<? super T, ? extends U> mapper) {
    Objects.requireNonNull(mapper, "mapper");
    var mapped = new LinkedHashSet<U>(elements.size());
    for (T element : elements) {
      mapped.add(Objects.requireNonNull(mapper.apply(element), "mapped"));
    }
    return new NonEmptySet<>(mapped);
  }

  /**
   * Keeps the elements that match a predicate.
   *
   * @param predicate tells which elements to keep
   * @return the elements kept, or an empty optional when none matches
   */
  public Optional<NonEmptySet<T>> filter(Predicate<? super T> predicate) {
    Objects.requireNonNull(predicate, "predicate");
    return from(elements.stream().filter(predicate).toList());
  }

  /**
   * Adds an element; an equal element already there stays where it is.
   *
   * @param element the element
   * @return the set with the element
   */
  public NonEmptySet<T> add(T element) {
    Objects.requireNonNull(element, "element");
    var added = new LinkedHashSet<>(elements);
    added.add(element);
    return new NonEmptySet<>(added);
  }

  /**
   * Joins two sets: the elements of this set first, then the new ones of the other.
   *
   * @param other the other set
   * @return the union
   */
  public NonEmptySet<T> union(NonEmptySet<? extends T> other) {
    Objects.requireNonNull(other, "other");
    var joined = new LinkedHashSet<T>(elements);
    joined.addAll(other.elements);
    return new NonEmptySet<>(joined);
  }

  /**
   * Reads the elements as a list, in order.
   *
   * @return the list
   */
  public NonEmptyList<T> toNonEmptyList() {
    List<T> ordered = List.copyOf(elements);
    return new NonEmptyList<>(ordered.getFirst(), ordered.subList(1, ordered.size()));
  }

  /**
   * Reads the elements as an unmodifiable set, in order.
   *
   * @return the set
   */
  public Set<T> toSet() {
    return Collections.unmodifiableSet(elements);
  }

  /**
   * Streams the elements, in order.
   *
   * @return the stream
   */
  public Stream<T> stream() {
    return elements.stream();
  }

  /**
   * Iterates over the elements, in order. The iterator does not support removal.
   *
   * @return the iterator
   */
  @Override
  public Iterator<T> iterator() {
    return toSet().iterator();
  }

  /**
   * Reads the set and rejects a stream that breaks its rules, as the factories do.
   *
   * @param input the stream
   * @throws IOException if the stream cannot be read
   * @throws ClassNotFoundException if a class of the stream is missing
   * @throws InvalidObjectException if the set is empty or holds {@code null}
   */
  private void readObject(ObjectInputStream input) throws IOException, ClassNotFoundException {
    input.defaultReadObject();
    if (elements == null || elements.isEmpty() || elements.contains(null)) {
      throw new InvalidObjectException("A NonEmptySet needs elements, none null.");
    }
  }

  /**
   * Replaces the set read from a stream with one that owns a copy of its elements: a forged stream
   * can hand out the elements it was read with, and changing them would empty the set.
   *
   * @return the set with copied elements
   */
  @Serial
  private Object readResolve() {
    return new NonEmptySet<>(new LinkedHashSet<>(elements));
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof NonEmptySet<?> set && elements.equals(set.elements);
  }

  @Override
  public int hashCode() {
    return elements.hashCode();
  }

  @Override
  public String toString() {
    return "NonEmptySet" + elements;
  }
}
