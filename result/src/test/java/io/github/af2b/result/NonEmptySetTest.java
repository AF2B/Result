package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InvalidObjectException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class NonEmptySetTest {

  private static NonEmptySet<String> set(String... elements) {
    return NonEmptySet.<String>from(List.of(elements)).orElseThrow();
  }

  @Test
  void ofTakesTheElementsInOrderOnce() {
    var words = NonEmptySet.of("b", "a", "b");
    assertEquals(set("b", "a"), words);
    assertEquals(List.of("b", "a"), List.copyOf(words.toSet()));
    assertEquals(NonEmptySet.of("b"), NonEmptySet.of("b", new String[0]));
    assertThrows(NullPointerException.class, () -> NonEmptySet.of("a", "b", null));
    assertThrows(NullPointerException.class, () -> NonEmptySet.of(null, "b"));
    assertThrows(NullPointerException.class, () -> NonEmptySet.of("a", (String[]) null));
  }

  @Test
  void keepsTheFirstOfEqualElementsInOrder() {
    var codes = set("INC", "EXC", "INC", "ALT");
    assertEquals(List.of("INC", "EXC", "ALT"), List.copyOf(codes.toSet()));
    assertEquals(3, codes.size());
    assertEquals("INC", codes.first());
    assertTrue(codes.contains("EXC"));
    assertFalse(codes.contains("TRF"));
  }

  @Test
  void needsAnElement() {
    assertEquals(Optional.empty(), NonEmptySet.from(List.of()));
    assertEquals(NonEmptySet.of("a"), set("a"));
    assertEquals(
        Optional.of(set("b", "a")), Stream.of("b", "a", "b").collect(NonEmptySet.toNonEmptySet()));
    assertEquals(Optional.empty(), Stream.<String>empty().collect(NonEmptySet.toNonEmptySet()));
  }

  @Test
  void rejectsNull() {
    assertThrows(NullPointerException.class, () -> NonEmptySet.of(null));
    assertThrows(NullPointerException.class, () -> NonEmptySet.from(null));
    assertThrows(NullPointerException.class, () -> NonEmptySet.from(Arrays.asList("a", null)));
    var codes = set("a");
    assertThrows(NullPointerException.class, () -> codes.map(element -> null));
    assertThrows(NullPointerException.class, () -> codes.map(null));
    assertThrows(NullPointerException.class, () -> codes.filter(null));
    assertThrows(NullPointerException.class, () -> codes.add(null));
    assertThrows(NullPointerException.class, () -> codes.union(null));
  }

  @Test
  void transforms() {
    var words = set("one", "two", "three");
    assertEquals(set("3", "5"), words.map(word -> String.valueOf(word.length())));
    assertEquals(Optional.of(set("two", "three")), words.filter(word -> word.startsWith("t")));
    assertEquals(Optional.empty(), words.filter(String::isEmpty));
    assertEquals(set("one", "two", "three", "four"), words.add("four"));
    assertEquals(words, words.add("two"));
    assertEquals(List.of("one", "two", "three"), List.copyOf(words.add("two").toSet()));
    assertEquals(set("one", "two", "three", "six"), words.union(set("two", "six")));
  }

  @Test
  void readsAsOtherTypes() {
    var words = set("b", "a");
    assertEquals(new NonEmptyList<>("b", List.of("a")), words.toNonEmptyList());
    assertEquals(NonEmptyList.of("b"), set("b").toNonEmptyList());
    assertEquals(List.of("b", "a"), words.stream().toList());
    var iterated = new ArrayList<String>();
    words.forEach(iterated::add);
    assertEquals(List.of("b", "a"), iterated);
    assertThrows(UnsupportedOperationException.class, () -> words.toSet().add("c"));
    var iterator = words.iterator();
    iterator.next();
    assertThrows(UnsupportedOperationException.class, iterator::remove);
  }

  @Test
  void comparesAsASet() {
    assertEquals(set("a", "b"), set("b", "a"));
    assertEquals(set("a", "b").hashCode(), set("b", "a").hashCode());
    assertEquals(set("a", "b").hashCode(), Set.of("a", "b").hashCode());
    assertNotEquals(set("a"), set("b"));
    assertNotEquals(set("a"), Set.of("a"));
    assertEquals("NonEmptySet[b, a]", set("b", "a").toString());
  }

  @Test
  void serializes() throws Exception {
    var words = set("b", "a");
    assertEquals(words, Serialized.roundTrip(words));
  }

  @Test
  void rejectsForgedStreams() throws Exception {
    assertThrows(InvalidObjectException.class, () -> Serialized.read(forged(Set::clear)));
    assertThrows(InvalidObjectException.class, () -> Serialized.read(forged(set -> set.add(null))));
    var missing = NonEmptySet.of("x");
    Serialized.field(missing, "elements").set(missing, null);
    byte[] bytes = Serialized.bytes(missing);
    assertThrows(InvalidObjectException.class, () -> Serialized.read(bytes));
  }

  @Test
  void keepsItsElementsFromAStreamThatSharesThem() throws Exception {
    var words = set("b", "a");
    var shared = new Serialized.Sharing(words, Serialized.field(words, "elements").get(words));
    var read = (Serialized.Sharing) Serialized.roundTrip(shared);
    ((Set<?>) read.part()).clear();
    assertEquals(words, read.whole());
  }

  // The bytes of a set whose elements were changed behind its back.
  @SuppressWarnings("unchecked")
  private static byte[] forged(java.util.function.Consumer<Set<Object>> change) throws Exception {
    var original = NonEmptySet.of("x");
    change.accept((Set<Object>) Serialized.field(original, "elements").get(original));
    return Serialized.bytes(original);
  }
}
