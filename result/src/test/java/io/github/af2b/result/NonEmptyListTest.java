package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class NonEmptyListTest {

  private static final NonEmptyList<Integer> SINGLE = NonEmptyList.of(1);
  private static final NonEmptyList<Integer> THREE = new NonEmptyList<>(1, List.of(2, 3));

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
}
