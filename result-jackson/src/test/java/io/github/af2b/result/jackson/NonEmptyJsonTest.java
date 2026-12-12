package io.github.af2b.result.jackson;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import java.util.List;
import org.junit.jupiter.api.Test;

class NonEmptyJsonTest {

  // Built per test: a mapper shared by every test would hide changes to the module.
  private final ObjectMapper mapper = new ObjectMapper().registerModule(new ResultModule());

  private static final TypeReference<NonEmptySet<Integer>> NUMBERS = new TypeReference<>() {};
  private static final TypeReference<NonEmptySet<Point>> POINTS = new TypeReference<>() {};
  private static final TypeReference<NonEmptyMap<String, Integer>> PRICES =
      new TypeReference<>() {};
  private static final TypeReference<NonEmptyMap<Integer, Point>> POINTS_BY_NUMBER =
      new TypeReference<>() {};

  /** A value with its own JSON object. */
  record Point(int x, int y) {}

  /** Collections inside another object. */
  record Catalog(NonEmptySet<String> tags, NonEmptyMap<String, Integer> prices) {}

  private static NonEmptySet<Integer> numbers(Integer... elements) {
    return NonEmptySet.from(List.of(elements)).orElseThrow();
  }

  @Test
  void readsASetFromAnArrayInItsOrder() throws Exception {
    NonEmptySet<Integer> read = mapper.readValue("[3,1,2,1]", NUMBERS);
    assertEquals(numbers(3, 1, 2), read);
    assertEquals(List.of(3, 1, 2), List.copyOf(read.toSet()));
    assertEquals(NonEmptySet.of(new Point(1, 2)), mapper.readValue("[{\"x\":1,\"y\":2}]", POINTS));
  }

  @Test
  void writesASetAsAnArray() throws Exception {
    assertEquals("[3,1,2]", mapper.writeValueAsString(numbers(3, 1, 2)));
  }

  @Test
  void writesAMapAsAnObjectInItsOrder() throws Exception {
    var prices = NonEmptyMap.of("tea", 3).put("coffee", 5);
    assertEquals("{\"tea\":3,\"coffee\":5}", mapper.writeValueAsString(prices));
  }

  @Test
  void readsAMapFromAnObjectInItsOrder() throws Exception {
    NonEmptyMap<String, Integer> read = mapper.readValue("{\"tea\":3,\"coffee\":5}", PRICES);
    assertEquals(NonEmptyMap.of("tea", 3).put("coffee", 5), read);
    assertEquals(List.of("tea", "coffee"), List.copyOf(read.toMap().keySet()));
  }

  @Test
  void readsTheTypesOfKeysAndValues() throws Exception {
    var points = NonEmptyMap.of(7, new Point(1, 2));
    assertEquals(points, mapper.readValue(mapper.writeValueAsString(points), POINTS_BY_NUMBER));
  }

  @Test
  void readsAndWritesThemInsideAnObject() throws Exception {
    var catalog = new Catalog(NonEmptySet.of("new"), NonEmptyMap.of("tea", 3));
    var json = mapper.writeValueAsString(catalog);
    assertEquals("{\"tags\":[\"new\"],\"prices\":{\"tea\":3}}", json);
    assertEquals(catalog, mapper.readValue(json, Catalog.class));
  }

  @Test
  void rejectsAnEmptySetOrOneWithNull() {
    for (var json : List.of("[]", "[1,null]", "{}", "1")) {
      assertThrows(MismatchedInputException.class, () -> mapper.readValue(json, NUMBERS), json);
    }
  }

  @Test
  void rejectsAnEmptyMapOrOneWithNull() {
    for (var json : List.of("{}", "{\"tea\":null}", "[]", "1")) {
      assertThrows(MismatchedInputException.class, () -> mapper.readValue(json, PRICES), json);
    }
  }

  @Test
  void rejectsNullCollections() {
    for (var json :
        List.of("{\"tags\":null,\"prices\":{\"tea\":3}}", "{\"tags\":[\"new\"],\"prices\":null}")) {
      assertThrows(
          MismatchedInputException.class, () -> mapper.readValue(json, Catalog.class), json);
    }
  }
}
