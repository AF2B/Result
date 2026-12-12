package io.github.af2b.result.jackson3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import io.github.af2b.result.Result;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

// Type ids are what @JsonTypeInfo and default typing, as in cache serializers, add to the JSON.
class TypeIdTest {

  private static final String OK = "io.github.af2b.result.Result$Ok";
  private static final String ERR = "io.github.af2b.result.Result$Err";
  private static final String MAP = "io.github.af2b.result.NonEmptyMap";
  private static final String SET = "io.github.af2b.result.NonEmptySet";

  // Jackson 3 refuses class names in JSON unless a validator allows them.
  private static final BasicPolymorphicTypeValidator TYPES =
      BasicPolymorphicTypeValidator.builder()
          .allowIfSubType("io.github.af2b.result.")
          .allowIfSubType("java.util.")
          .build();

  private final JsonMapper mapper =
      JsonMapper.builder().addModule(new ResultModule()).polymorphicTypeValidator(TYPES).build();

  /** Content of any type, written with its class. */
  record Box(@JsonTypeInfo(use = JsonTypeInfo.Id.CLASS) Object content) {}

  /** Content of any type, written with its class around it. */
  record WrappedBox(
      @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, include = JsonTypeInfo.As.WRAPPER_ARRAY)
          Object content) {}

  private Object roundTrip(Object content, String json) {
    String written = mapper.writeValueAsString(new Box(content));
    assertEquals(json, written);
    return mapper.readValue(written, Box.class).content();
  }

  @Test
  void writesAndReadsTheClassOfAResultAsAProperty() {
    assertEquals(
        Result.ok(1),
        roundTrip(Result.ok(1), "{\"content\":{\"@class\":\"" + OK + "\",\"ok\":1}}"));
    assertEquals(
        Result.err("no"),
        roundTrip(Result.err("no"), "{\"content\":{\"@class\":\"" + ERR + "\",\"err\":\"no\"}}"));
    assertEquals(
        Result.ok(1),
        mapper
            .readValue("{\"content\":{\"ok\":1,\"@class\":\"" + OK + "\"}}", Box.class)
            .content());
  }

  @Test
  void writesAndReadsTheClassOfAResultAroundIt() {
    String json = mapper.writeValueAsString(new WrappedBox(Result.ok(1)));
    assertEquals("{\"content\":[\"" + OK + "\",{\"ok\":1}]}", json);
    assertEquals(Result.ok(1), mapper.readValue(json, WrappedBox.class).content());
  }

  @Test
  void writesAndReadsTheClassOfAMap() {
    var prices = NonEmptyMap.from(Map.of("basic", 1)).orElseThrow();
    assertEquals(
        prices, roundTrip(prices, "{\"content\":{\"@class\":\"" + MAP + "\",\"basic\":1}}"));
  }

  @Test
  void writesAndReadsTheClassOfASet() {
    var tags = NonEmptySet.from(List.of("a")).orElseThrow();
    assertEquals(tags, roundTrip(tags, "{\"content\":[\"" + SET + "\",[\"a\"]]}"));
  }

  @Test
  void readsBackWithDefaultTyping() {
    var typed =
        JsonMapper.builder()
            .addModule(new ResultModule())
            .polymorphicTypeValidator(TYPES)
            .activateDefaultTyping(TYPES, DefaultTyping.NON_FINAL, JsonTypeInfo.As.PROPERTY)
            .build();
    var nested = Result.ok(List.of(Result.err("no")));
    var box = new Box(nested);
    assertEquals(box, typed.readValue(typed.writeValueAsString(box), Box.class));
  }

  @Test
  void rejectsAFieldThatTheTypeIdDoesNotAdmit() {
    assertThrows(
        MismatchedInputException.class,
        () -> mapper.readValue("{\"content\":{\"@class\":\"" + OK + "\",\"err\":1}}", Box.class));
    assertThrows(
        MismatchedInputException.class,
        () -> mapper.readValue("{\"content\":{\"@class\":\"" + ERR + "\",\"ok\":1}}", Box.class));
    var noField =
        assertThrows(
            MismatchedInputException.class,
            () -> mapper.readValue("{\"content\":{\"@class\":\"" + OK + "\"}}", Box.class));
    assertTrue(noField.getMessage().startsWith("A result needs an \"ok\" or an \"err\" field"));
    var noEntry =
        assertThrows(
            MismatchedInputException.class,
            () -> mapper.readValue("{\"content\":{\"@class\":\"" + MAP + "\"}}", Box.class));
    assertTrue(noEntry.getMessage().startsWith("A NonEmptyMap needs an entry"));
  }
}
