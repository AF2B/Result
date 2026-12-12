package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InvalidObjectException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class NonEmptyMapTest {

  private static NonEmptyMap<String, Integer> prices() {
    var entries = new LinkedHashMap<String, Integer>();
    entries.put("basic", 300);
    entries.put("premium", 900);
    return NonEmptyMap.<String, Integer>from(entries).orElseThrow();
  }

  @Test
  void readsEntriesInOrder() {
    var prices = prices();
    assertEquals(2, prices.size());
    assertEquals(Optional.of(900), prices.get("premium"));
    assertEquals(Optional.empty(), prices.get("gold"));
    assertTrue(prices.containsKey("basic"));
    assertFalse(prices.containsKey("gold"));
    assertEquals(List.of("basic", "premium"), List.copyOf(prices.keys().toSet()));
    assertEquals(new NonEmptyList<>(300, List.of(900)), prices.values());
    assertEquals(
        List.of(Map.entry("basic", 300), Map.entry("premium", 900)), prices.stream().toList());
    assertThrows(UnsupportedOperationException.class, () -> prices.toMap().put("gold", 1));
    assertThrows(
        UnsupportedOperationException.class,
        () -> prices.stream().findFirst().orElseThrow().setValue(1));
  }

  @Test
  void needsAnEntry() {
    assertEquals(Optional.empty(), NonEmptyMap.from(Map.of()));
    assertEquals(
        NonEmptyMap.of("basic", 300), NonEmptyMap.from(Map.of("basic", 300)).orElseThrow());
  }

  @Test
  void rejectsNull() {
    var withNullValue = new HashMap<String, Integer>();
    withNullValue.put("basic", null);
    var withNullKey = new HashMap<String, Integer>();
    withNullKey.put(null, 1);
    assertThrows(NullPointerException.class, () -> NonEmptyMap.of(null, 1));
    assertThrows(NullPointerException.class, () -> NonEmptyMap.of("a", null));
    assertThrows(NullPointerException.class, () -> NonEmptyMap.from(null));
    assertThrows(NullPointerException.class, () -> NonEmptyMap.from(withNullValue));
    assertThrows(NullPointerException.class, () -> NonEmptyMap.from(withNullKey));
    var prices = prices();
    assertThrows(NullPointerException.class, () -> prices.put(null, 1));
    assertThrows(NullPointerException.class, () -> prices.put("a", null));
    assertThrows(NullPointerException.class, () -> prices.mapValues(null));
    assertThrows(NullPointerException.class, () -> prices.mapValues(value -> null));
  }

  @Test
  void transforms() {
    var prices = prices();
    var raised = prices.mapValues(price -> price + 30);
    assertEquals(Optional.of(330), raised.get("basic"));
    assertEquals(List.of("basic", "premium"), List.copyOf(raised.keys().toSet()));
    var replaced = prices.put("basic", 310).put("gold", 1500);
    assertEquals(List.of("basic", "premium", "gold"), List.copyOf(replaced.keys().toSet()));
    assertEquals(Optional.of(310), replaced.get("basic"));
    assertEquals(Optional.of(300), prices.get("basic"));
  }

  @Test
  void keepsTheEntriesThatMatch() {
    var prices = prices().put("gold", 1500);
    var expensive = prices.filter((plan, price) -> price > 500).orElseThrow();
    assertEquals(List.of("premium", "gold"), List.copyOf(expensive.keys().toSet()));
    assertEquals(Optional.of(900), expensive.get("premium"));
    assertEquals(
        NonEmptyMap.of("basic", 300),
        prices.filter((plan, price) -> plan.equals("basic")).orElseThrow());
    assertEquals(prices, prices.filter((plan, price) -> true).orElseThrow());
    assertEquals(Optional.empty(), prices.filter((plan, price) -> false));
    assertThrows(NullPointerException.class, () -> prices.filter(null));
  }

  @Test
  void comparesAsAMap() {
    assertEquals(prices(), prices());
    assertEquals(prices().hashCode(), Map.of("basic", 300, "premium", 900).hashCode());
    assertNotEquals(prices(), NonEmptyMap.of("basic", 300));
    assertNotEquals(prices(), Map.of("basic", 300, "premium", 900));
    assertEquals("NonEmptyMap{basic=300, premium=900}", prices().toString());
  }

  @Test
  void serializes() throws Exception {
    assertEquals(prices(), Serialized.roundTrip(prices()));
  }

  @Test
  void keepsItsEntriesFromAStreamThatSharesThem() throws Exception {
    var prices = prices();
    var shared = new Serialized.Sharing(prices, Serialized.field(prices, "entries").get(prices));
    var read = (Serialized.Sharing) Serialized.roundTrip(shared);
    ((Map<?, ?>) read.part()).clear();
    assertEquals(prices(), read.whole());
  }

  @Test
  void rejectsForgedStreams() throws Exception {
    assertThrows(InvalidObjectException.class, () -> Serialized.read(forged(Map::clear)));
    assertThrows(
        InvalidObjectException.class, () -> Serialized.read(forged(map -> map.put(null, 1))));
    assertThrows(
        InvalidObjectException.class, () -> Serialized.read(forged(map -> map.put("x", null))));
    var missing = NonEmptyMap.of("x", 1);
    Serialized.field(missing, "entries").set(missing, null);
    byte[] bytes = Serialized.bytes(missing);
    assertThrows(InvalidObjectException.class, () -> Serialized.read(bytes));
  }

  @SuppressWarnings("unchecked")
  private static byte[] forged(Consumer<Map<Object, Object>> change) throws Exception {
    var original = NonEmptyMap.of("x", 1);
    change.accept((Map<Object, Object>) Serialized.field(original, "entries").get(original));
    return Serialized.bytes(original);
  }
}
