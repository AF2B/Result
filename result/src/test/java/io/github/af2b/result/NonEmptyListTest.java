package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class NonEmptyListTest {

  private static final NonEmptyList<Integer> SINGLE = NonEmptyList.of(1);
  private static final NonEmptyList<Integer> THREE = new NonEmptyList<>(1, List.of(2, 3));

  @Test
  void zipCombinesThePositionsInOrder() {
    var calls = new ArrayList<String>();
    var zipped =
        NonEmptyList.of(1, 2, 3)
            .zip(
                NonEmptyList.of("a", "b"),
                (number, letter) -> {
                  calls.add(number + letter);
                  return number + letter;
                });
    assertEquals(List.of("1a", "2b"), calls);
    assertEquals(NonEmptyList.of("1a", "2b"), zipped);
  }

  @Test
  void toNonEmptySetKeepsTheFirstOfEqualElementsInOrder() {
    var plans = NonEmptyList.of("PREMIUM", "BASIC", "PREMIUM", "DENTAL", "BASIC").toNonEmptySet();
    assertEquals(NonEmptySet.of("PREMIUM", "BASIC", "DENTAL"), plans);
    assertEquals(List.of("PREMIUM", "BASIC", "DENTAL"), List.copyOf(plans.toSet()));
    assertEquals(NonEmptySet.of("BASIC"), NonEmptyList.of("BASIC").toNonEmptySet());
  }

  @Test
  void iteratesHeadFirstAndStopsAtTheEnd() {
    var iterator = THREE.iterator();
    var seen = new ArrayList<Integer>();
    while (iterator.hasNext()) {
      seen.add(iterator.next());
    }
    assertEquals(List.of(1, 2, 3), seen);
    assertThrows(NoSuchElementException.class, iterator::next);

    var single = SINGLE.iterator();
    assertTrue(single.hasNext());
    assertEquals(1, single.next());
    assertFalse(single.hasNext());
    assertThrows(NoSuchElementException.class, single::next);
  }

  @Test
  void ofTakesTheElementsInOrder() {
    assertEquals(THREE, NonEmptyList.of(1, 2, 3));
    assertEquals(SINGLE, NonEmptyList.of(1, new Integer[0]));
    assertThrows(NullPointerException.class, () -> NonEmptyList.of(1, 2, null));
    assertThrows(NullPointerException.class, () -> NonEmptyList.of(null, 2));
    assertThrows(NullPointerException.class, () -> NonEmptyList.of(1, (Integer[]) null));
  }

  @Test
  void namesAMissingPart() {
    assertEquals(
        "head",
        assertThrows(NullPointerException.class, () -> new NonEmptyList<>(null, List.of()))
            .getMessage());
    assertEquals(
        "tail",
        assertThrows(NullPointerException.class, () -> new NonEmptyList<>(1, null)).getMessage());
  }

  @Test
  void flatMapJoinsTheListsInOrder() {
    assertEquals(
        new NonEmptyList<>(1, List.of(10, 2, 20, 3, 30)),
        THREE.flatMap(element -> new NonEmptyList<>(element, List.of(element * 10))));
    assertEquals(NonEmptyList.of("1"), SINGLE.flatMap(element -> NonEmptyList.of("" + element)));
    assertThrows(NullPointerException.class, () -> THREE.flatMap(null));
    assertThrows(NullPointerException.class, () -> SINGLE.flatMap(element -> null));
    assertThrows(
        NullPointerException.class,
        () -> THREE.flatMap(element -> element == 1 ? NonEmptyList.of(element) : null));
  }

  @Test
  void filterMayLeaveNothing() {
    assertEquals(
        Optional.of(new NonEmptyList<>(1, List.of(3))), THREE.filter(element -> element != 2));
    assertEquals(Optional.of(NonEmptyList.of(3)), THREE.filter(element -> element == 3));
    assertEquals(Optional.empty(), THREE.filter(element -> element > 3));
    assertThrows(NullPointerException.class, () -> THREE.filter(null));
  }

  @Test
  void appendAddsAtTheEnd() {
    assertEquals(new NonEmptyList<>(1, List.of(9)), SINGLE.append(9));
    assertEquals(new NonEmptyList<>(1, List.of(2, 3, 9)), THREE.append(9));
    assertThrows(NullPointerException.class, () -> SINGLE.append(null));
  }

  @Test
  void prependAddsAtTheStart() {
    assertEquals(new NonEmptyList<>(9, List.of(1)), SINGLE.prepend(9));
    assertEquals(new NonEmptyList<>(9, List.of(1, 2, 3)), THREE.prepend(9));
    assertThrows(NullPointerException.class, () -> SINGLE.prepend(null));
  }

  @Test
  void lastReadsTheFinalElement() {
    assertEquals(1, SINGLE.last());
    assertEquals(3, THREE.last());
  }

  @Test
  void streamReadsHeadFirst() {
    assertEquals(List.of(1, 2, 3), THREE.stream().toList());
    assertEquals(List.of(1), SINGLE.stream().toList());
  }

  @Test
  void collectsAStream() {
    assertEquals(Optional.of(THREE), Stream.of(1, 2, 3).collect(NonEmptyList.toNonEmptyList()));
    assertEquals(Optional.empty(), Stream.<Integer>empty().collect(NonEmptyList.toNonEmptyList()));
  }

  @Test
  void sortedKeepsEqualElementsInOrder() {
    var words = new NonEmptyList<>("bb", List.of("a", "cc", "d"));
    assertEquals(
        new NonEmptyList<>("a", List.of("d", "bb", "cc")),
        words.sorted(Comparator.comparingInt(String::length)));
    assertEquals(new NonEmptyList<>(3, List.of(2, 1)), THREE.sorted(Comparator.reverseOrder()));
    assertEquals(SINGLE, SINGLE.sorted(Comparator.naturalOrder()));
    assertThrows(NullPointerException.class, () -> THREE.sorted(null));
  }

  @Test
  void distinctKeepsTheFirstOccurrence() {
    assertEquals(THREE, new NonEmptyList<>(1, List.of(2, 1, 3, 2)).distinct());
    assertEquals(SINGLE, new NonEmptyList<>(1, List.of(1, 1)).distinct());
    assertEquals(THREE, THREE.distinct());
  }

  @Test
  void zipStopsAtTheShorterList() {
    var letters = new NonEmptyList<>("a", List.of("b"));
    assertEquals(new NonEmptyList<>("1a", List.of("2b")), THREE.zip(letters, (n, s) -> n + s));
    assertEquals(new NonEmptyList<>("a1", List.of("b2")), letters.zip(THREE, (s, n) -> s + n));
    assertEquals(NonEmptyList.of("1a"), SINGLE.zip(letters, (n, s) -> n + s));
    assertThrows(NullPointerException.class, () -> THREE.zip(null, (n, s) -> n));
    assertThrows(NullPointerException.class, () -> THREE.zip(letters, null));
    assertThrows(NullPointerException.class, () -> THREE.zip(letters, (n, s) -> null));
  }

  @Test
  void groupByKeepsTheOrderOfKeysAndElements() {
    var numbers = new NonEmptyList<>(3, List.of(1, 4, 6, 5));
    Map<Boolean, NonEmptyList<Integer>> groups = numbers.groupBy(number -> number % 2 == 0);

    var expected = new LinkedHashMap<Boolean, NonEmptyList<Integer>>();
    expected.put(false, new NonEmptyList<>(3, List.of(1, 5)));
    expected.put(true, new NonEmptyList<>(4, List.of(6)));
    assertEquals(expected, groups);
    assertEquals(List.of(false, true), List.copyOf(groups.keySet()));
    assertEquals(Map.of(1, SINGLE), SINGLE.groupBy(number -> number));
    assertThrows(UnsupportedOperationException.class, () -> groups.put(true, SINGLE));
    assertThrows(NullPointerException.class, () -> THREE.groupBy(null));
    assertThrows(NullPointerException.class, () -> THREE.groupBy(number -> null));
  }
}
