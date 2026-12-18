package io.github.af2b.result.fuzz;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import io.github.af2b.result.Result;
import io.github.af2b.result.jackson.ResultModule;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Feeds arbitrary bytes to the Jackson 2 module, through a result and the non-empty
 * collections. Rejecting the input with a Jackson exception is
 * fine; any other exception, or JSON that does not read back as the same result, is a bug.
 */
public final class Jackson2Fuzzer {

  private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new ResultModule());
  private static final TypeReference<
          Result<NonEmptyList<Integer>, NonEmptyMap<String, NonEmptySet<String>>>>
      TYPE = new TypeReference<>() {};

  private Jackson2Fuzzer() {}

  /**
   * Runs one input; the entry point Jazzer calls.
   *
   * @param input the bytes to read as JSON
   */
  public static void fuzzerTestOneInput(byte[] input) {
    Result<NonEmptyList<Integer>, NonEmptyMap<String, NonEmptySet<String>>> read;
    try {
      read = MAPPER.readValue(input, TYPE);
    } catch (IOException rejected) {
      return;
    }
    RoundTrip.require(read, readBack(read));
  }

  private static Result<NonEmptyList<Integer>, NonEmptyMap<String, NonEmptySet<String>>> readBack(
      Result<NonEmptyList<Integer>, NonEmptyMap<String, NonEmptySet<String>>> read) {
    try {
      return MAPPER.readValue(MAPPER.writeValueAsBytes(read), TYPE);
    } catch (IOException failure) {
      throw new UncheckedIOException("a written result does not read back", failure);
    }
  }
}
