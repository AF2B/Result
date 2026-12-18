package io.github.af2b.result.fuzz;

import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import io.github.af2b.result.Result;
import io.github.af2b.result.jackson3.ResultModule;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Feeds arbitrary bytes to the Jackson 3 module, through a result and the non-empty
 * collections. Rejecting the input with a Jackson exception is
 * fine; any other exception, or JSON that does not read back as the same result, is a bug.
 */
public final class Jackson3Fuzzer {

  private static final JsonMapper MAPPER =
      JsonMapper.builder().addModule(new ResultModule()).build();
  private static final TypeReference<
          Result<NonEmptyList<Integer>, NonEmptyMap<String, NonEmptySet<String>>>>
      TYPE = new TypeReference<>() {};

  private Jackson3Fuzzer() {}

  /**
   * Runs one input; the entry point Jazzer calls.
   *
   * @param input the bytes to read as JSON
   */
  public static void fuzzerTestOneInput(byte[] input) {
    Result<NonEmptyList<Integer>, NonEmptyMap<String, NonEmptySet<String>>> read;
    try {
      read = MAPPER.readValue(input, TYPE);
    } catch (JacksonException rejected) {
      return;
    }
    RoundTrip.require(read, MAPPER.readValue(MAPPER.writeValueAsBytes(read), TYPE));
  }
}
