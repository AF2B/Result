package io.github.af2b.result.jackson;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.Version;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Test;

class ResultModuleTest {

  // Built per test: a mapper shared by every test would hide changes to the module.
  private final ObjectMapper mapper = new ObjectMapper().registerModule(new ResultModule());

  private static final TypeReference<Result<Integer, String>> NUMBER_OR_TEXT =
      new TypeReference<>() {};
  private static final TypeReference<Result<Point, Problem>> POINT_OR_PROBLEM =
      new TypeReference<>() {};
  private static final int VALUE = 7;
  private static final String FAILURE = "failure";
  private static final int MAX_ERROR_LENGTH = 5;

  /** A value with its own JSON object. */
  record Point(int x, int y) {}

  /** An error with its own JSON object. */
  record Problem(String code) {}

  /** A result inside another object. */
  record Envelope(Result<Integer, String> outcome) {}

  private Result<Integer, String> read(String json) throws JsonProcessingException {
    return mapper.readValue(json, NUMBER_OR_TEXT);
  }

  @Test
  void writesBothCases() throws JsonProcessingException {
    assertEquals("{\"ok\":7}", mapper.writeValueAsString(Result.ok(VALUE)));
    assertEquals("{\"err\":\"failure\"}", mapper.writeValueAsString(Result.err(FAILURE)));
  }

  @Test
  void readsBothCasesWithTheDeclaredTypes() throws JsonProcessingException {
    assertEquals(Result.ok(VALUE), read("{\"ok\":7}"));
    assertEquals(Result.err(FAILURE), read("{\"err\":\"failure\"}"));
    assertEquals(
        Result.ok(new Point(1, 2)),
        mapper.readValue("{\"ok\":{\"x\":1,\"y\":2}}", POINT_OR_PROBLEM));
    assertEquals(
        Result.err(new Problem("E1")),
        mapper.readValue("{\"err\":{\"code\":\"E1\"}}", POINT_OR_PROBLEM));
  }

  @Test
  void writesUnitByItsName() throws JsonProcessingException {
    var json = mapper.writeValueAsString(Result.ok(Unit.INSTANCE));
    assertEquals("{\"ok\":\"INSTANCE\"}", json);
    assertEquals(
        Result.ok(Unit.INSTANCE),
        mapper.readValue(json, new TypeReference<Result<Unit, String>>() {}));
  }

  @Test
  void writesManyResultsInARow() throws JsonProcessingException {
    List<Result<Integer, String>> results = List.of(Result.ok(VALUE), Result.err(FAILURE));

    assertEquals("[{\"ok\":7},{\"err\":\"failure\"}]", mapper.writeValueAsString(results));
  }

  @Test
  void leavesOtherTypesToJackson() throws JsonProcessingException {
    assertEquals("{\"x\":1,\"y\":2}", mapper.writeValueAsString(new Point(1, 2)));
    assertEquals(new Point(1, 2), mapper.readValue("{\"x\":1,\"y\":2}", Point.class));
  }

  @Test
  void handlesAResultInsideAnotherObject() throws JsonProcessingException {
    var envelope = new Envelope(Result.err(FAILURE));
    String json = mapper.writeValueAsString(envelope);

    assertEquals("{\"outcome\":{\"err\":\"failure\"}}", json);
    assertEquals(envelope, mapper.readValue(json, Envelope.class));
  }

  @Test
  void rejectsJsonOfAnyOtherShape() {
    for (String json :
        List.of(
            "null",
            "[]",
            "7",
            "{}",
            "{\"ok\":null}",
            "{\"err\":null}",
            "{\"value\":7}",
            "{\"ok\":7,\"err\":\"failure\"}",
            "{\"ok\":\"seven\"}")) {
      assertThrows(MismatchedInputException.class, () -> read(json), json);
    }
  }

  @Test
  void rejectsANullOrMissingResultInsideAnotherObject() {
    assertThrows(
        MismatchedInputException.class,
        () -> mapper.readValue("{\"outcome\":null}", Envelope.class));
    assertThrows(MismatchedInputException.class, () -> mapper.readValue("{}", Envelope.class));
  }

  @Test
  void namesItself() {
    var module = new ResultModule();

    assertEquals("ResultModule", module.getModuleName());
    assertEquals(Version.unknownVersion(), module.version());
  }

  @Provide
  Arbitrary<Result<Integer, String>> results() {
    Arbitrary<Result<Integer, String>> successes = Arbitraries.integers().map(Result::ok);
    Arbitrary<Result<Integer, String>> failures =
        Arbitraries.strings().ofMaxLength(MAX_ERROR_LENGTH).map(Result::err);
    return Arbitraries.oneOf(List.of(successes, failures));
  }

  @Property
  void readsBackWhatItWrites(@ForAll("results") Result<Integer, String> result)
      throws JsonProcessingException {
    assertEquals(result, read(mapper.writeValueAsString(result)));
  }
}
