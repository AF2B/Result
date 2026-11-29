package io.github.af2b.result.fuzz;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.af2b.result.Result;
import io.github.af2b.result.jackson.ResultModule;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

/**
 * Feeds arbitrary bytes to the Jackson 2 module. Rejecting the input with a Jackson exception is
 * fine; any other exception, or JSON that does not read back as the same result, is a bug.
 */
public final class Jackson2Fuzzer {

  private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new ResultModule());
  private static final TypeReference<Result<List<Integer>, Map<String, String>>> TYPE =
      new TypeReference<>() {};

  private Jackson2Fuzzer() {}

  /**
   * Runs one input; the entry point Jazzer calls.
   *
   * @param input the bytes to read as JSON
   */
  public static void fuzzerTestOneInput(byte[] input) {
    Result<List<Integer>, Map<String, String>> read;
    try {
      read = MAPPER.readValue(input, TYPE);
    } catch (IOException rejected) {
      return;
    }
    RoundTrip.require(read, readBack(read));
  }

  private static Result<List<Integer>, Map<String, String>> readBack(
      Result<List<Integer>, Map<String, String>> read) {
    try {
      return MAPPER.readValue(MAPPER.writeValueAsBytes(read), TYPE);
    } catch (IOException failure) {
      throw new UncheckedIOException("a written result does not read back", failure);
    }
  }
}
