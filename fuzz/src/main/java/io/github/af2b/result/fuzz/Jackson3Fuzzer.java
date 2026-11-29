package io.github.af2b.result.fuzz;

import io.github.af2b.result.Result;
import io.github.af2b.result.jackson3.ResultModule;
import java.util.List;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Feeds arbitrary bytes to the Jackson 3 module. Rejecting the input with a Jackson exception is
 * fine; any other exception, or JSON that does not read back as the same result, is a bug.
 */
public final class Jackson3Fuzzer {

  private static final JsonMapper MAPPER =
      JsonMapper.builder().addModule(new ResultModule()).build();
  private static final TypeReference<Result<List<Integer>, Map<String, String>>> TYPE =
      new TypeReference<>() {};

  private Jackson3Fuzzer() {}

  /**
   * Runs one input; the entry point Jazzer calls.
   *
   * @param input the bytes to read as JSON
   */
  public static void fuzzerTestOneInput(byte[] input) {
    Result<List<Integer>, Map<String, String>> read;
    try {
      read = MAPPER.readValue(input, TYPE);
    } catch (JacksonException rejected) {
      return;
    }
    RoundTrip.require(read, MAPPER.readValue(MAPPER.writeValueAsBytes(read), TYPE));
  }
}
