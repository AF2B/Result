package io.github.af2b.result.jackson;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import io.github.af2b.result.Result;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

// Type ids are what @JsonTypeInfo and default typing, as in cache serializers, add to the JSON.
class TypeIdTest {

  private static final String OK = "io.github.af2b.result.Result$Ok";
  private static final String ERR = "io.github.af2b.result.Result$Err";
  private static final String MAP = "io.github.af2b.result.NonEmptyMap";
  private static final String SET = "io.github.af2b.result.NonEmptySet";

  private final ObjectMapper mapper = new ObjectMapper().registerModule(new ResultModule());

  /** Content of any type, written with its class. */
  record Box(@JsonTypeInfo(use = JsonTypeInfo.Id.CLASS) Object content) {}

  /** Content of any type, written with its class around it. */
  record WrappedBox(
      @JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, include = JsonTypeInfo.As.WRAPPER_ARRAY)
          Object content) {}

  private Object roundTrip(Object content, String json) throws JsonProcessingException {
    String written = mapper.writeValueAsString(new Box(content));
    assertEquals(json, written);
    return mapper.readValue(written, Box.class).content();
  }

  @Test
  void writesAndReadsTheClassOfAResultAsAProperty() throws JsonProcessingException {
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
  void writesAndReadsTheClassOfAResultAroundIt() throws JsonProcessingException {
    String json = mapper.writeValueAsString(new WrappedBox(Result.ok(1)));
    assertEquals("{\"content\":[\"" + OK + "\",{\"ok\":1}]}", json);
    assertEquals(Result.ok(1), mapper.readValue(json, WrappedBox.class).content());
  }

  @Test
  void writesAndReadsTheClassOfAMap() throws JsonProcessingException {
    var prices = NonEmptyMap.from(Map.of("basic", 1)).orElseThrow();
    assertEquals(
        prices, roundTrip(prices, "{\"content\":{\"@class\":\"" + MAP + "\",\"basic\":1}}"));
  }

  @Test
  void writesAndReadsTheClassOfASet() throws JsonProcessingException {
    var tags = NonEmptySet.from(List.of("a")).orElseThrow();
    assertEquals(tags, roundTrip(tags, "{\"content\":[\"" + SET + "\",[\"a\"]]}"));
  }

  @Test
  void readsBackWithDefaultTyping() throws JsonProcessingException {
    var typed = new ObjectMapper().registerModule(new ResultModule());
    typed.activateDefaultTyping(
        BasicPolymorphicTypeValidator.builder().allowIfBaseType(Object.class).build(),
        ObjectMapper.DefaultTyping.NON_FINAL,
        JsonTypeInfo.As.PROPERTY);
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
