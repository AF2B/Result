package io.github.af2b.result;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serial;
import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * An immutable map with at least one entry, in the order the keys were first added. It is
 * serializable when its keys and values are.
 *
 * {@snippet class=io.github.af2b.result.snippets.CoreSnippetsTest region=nonEmptyMap}
 *
 * @param <K> type of the keys
 * @param <V> type of the values
 * @since 7
 */
public final class NonEmptyMap<K, V> implements Serializable {

  private static final long serialVersionUID = 1L;

  /**
   * The entries, never empty, with no {@code null} key or value, in order of addition. Never
   * modified after construction.
   *
   * @serial
   */
  private final LinkedHashMap<K, V> entries;

  // Only a LinkedHashMap keeps the order, which callers build on purpose.
  @SuppressWarnings("NonApiType")
  private NonEmptyMap(LinkedHashMap<K, V> entries) {
    this.entries = entries;
  }

  /**
   * Builds a map of one entry.
   *
   * @param key the key
   * @param value the value
   * @param <K> type of the key
   * @param <V> type of the value
   * @return the map
   */
  public static <K, V> NonEmptyMap<K, V> of(K key, V value) {
    var entries = new LinkedHashMap<K, V>();
    entries.put(Objects.requireNonNull(key, "key"), Objects.requireNonNull(value, "value"));
    return new NonEmptyMap<>(entries);
  }

  /**
   * Builds a map from one that may be empty.
   *
   * @param entries the entries, with no {@code null} key or value
   * @param <K> type of the keys
   * @param <V> type of the values
   * @return the map, or an empty optional when there is no entry
   * @throws NullPointerException if the map, a key or a value is {@code null}
   */
  public static <K, V> Optional<NonEmptyMap<K, V>> from(Map<? extends K, ? extends V> entries) {
    Objects.requireNonNull(entries, "entries");
    var copied = new LinkedHashMap<K, V>(entries.size());
    entries.forEach((key, value) ->
        copied.put(Objects.requireNonNull(key, "key"), Objects.requireNonNull(value, "value")));
    return copied.isEmpty() ? Optional.empty() : Optional.of(new NonEmptyMap<>(copied));
  }

  /**
   * Counts the entries.
   *
   * @return the number of entries, at least one
   */
  public int size() {
    return entries.size();
  }

  /**
   * Reads the value of a key.
   *
   * @param key the key
   * @return the value, or an empty optional when the key is absent
   */
  public Optional<V> get(Object key) {
    return Optional.ofNullable(entries.get(key));
  }

  /**
   * Tells whether the map has a key.
   *
   * @param key the key
   * @return {@code true} when the key is present
   */
  public boolean containsKey(Object key) {
    return entries.containsKey(key);
  }

  /**
   * Reads the keys, in order.
   *
   * @return the keys
   */
  public NonEmptySet<K> keys() {
    return NonEmptySet.from(entries.keySet()).orElseThrow();
  }

  /**
   * Reads the values, in the order of their keys.
   *
   * @return the values
   */
  public NonEmptyList<V> values() {
    return NonEmptyList.<V>from(entries.values().stream().toList()).orElseThrow();
  }

  /**
   * Adds an entry, or replaces the value of a key that is already there, which keeps its place.
   *
   * @param key the key
   * @param value the value
   * @return the map with the entry
   */
  public NonEmptyMap<K, V> put(K key, V value) {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(value, "value");
    var added = new LinkedHashMap<>(entries);
    added.put(key, value);
    return new NonEmptyMap<>(added);
  }

  /**
   * Transforms every value, keeping the keys.
   *
   * @param mapper transforms a value; never returns {@code null}
   * @param <W> type of the new values
   * @return the map of the new values
   */
  public <W> NonEmptyMap<K, W> mapValues(Function<? super V, ? extends W> mapper) {
    Objects.requireNonNull(mapper, "mapper");
    var mapped = new LinkedHashMap<K, W>(entries.size());
    entries.forEach(
        (key, value) -> mapped.put(key, Objects.requireNonNull(mapper.apply(value), "mapped")));
    return new NonEmptyMap<>(mapped);
  }

  /**
   * Keeps the entries that match a predicate, in order.
   *
   * @param predicate tells which entries to keep, from the key and the value
   * @return the entries kept, or an empty optional when none matches
   * @since 8
   */
  public Optional<NonEmptyMap<K, V>> filter(BiPredicate<? super K, ? super V> predicate) {
    Objects.requireNonNull(predicate, "predicate");
    var kept = new LinkedHashMap<K, V>();
    entries.forEach((key, value) -> {
      if (predicate.test(key, value)) {
        kept.put(key, value);
      }
    });
    return kept.isEmpty() ? Optional.empty() : Optional.of(new NonEmptyMap<>(kept));
  }

  /**
   * Reads the entries as an unmodifiable map, in order.
   *
   * @return the map
   */
  public Map<K, V> toMap() {
    return Collections.unmodifiableMap(entries);
  }

  /**
   * Streams the entries, in order.
   *
   * @return the stream
   */
  public Stream<Map.Entry<K, V>> stream() {
    return toMap().entrySet().stream();
  }

  /**
   * Reads the map and rejects a stream that breaks its rules, as the factories do.
   *
   * @param input the stream
   * @throws IOException if the stream cannot be read
   * @throws ClassNotFoundException if a class of the stream is missing
   * @throws InvalidObjectException if the map is empty or holds {@code null}
   */
  private void readObject(ObjectInputStream input) throws IOException, ClassNotFoundException {
    input.defaultReadObject();
    if (entries == null
        || entries.isEmpty()
        || entries.containsKey(null)
        || entries.containsValue(null)) {
      throw new InvalidObjectException("A NonEmptyMap needs entries, no key or value null.");
    }
  }

  /**
   * Replaces the map read from a stream with one that owns a copy of its entries: a forged stream
   * can hand out the entries it was read with, and changing them would empty the map.
   *
   * @return the map with copied entries
   */
  @Serial
  private Object readResolve() {
    return new NonEmptyMap<>(new LinkedHashMap<>(entries));
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof NonEmptyMap<?, ?> map && entries.equals(map.entries);
  }

  @Override
  public int hashCode() {
    return entries.hashCode();
  }

  @Override
  public String toString() {
    return "NonEmptyMap" + entries;
  }
}
