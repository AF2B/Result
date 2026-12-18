package io.github.af2b.result.fuzz;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

// Runs the fuzz targets on a few inputs, so a broken target fails the build before it
// reaches ClusterFuzzLite.
class FuzzersTest {

  private static final List<String> SEEDS =
      List.of(
          "{\"ok\":{\"head\":1,\"tail\":[2,3]}}",
          "{\"ok\":{\"head\":1,\"tail\":[]}}",
          "{\"ok\":{\"head\":1}}",
          "{\"ok\":{\"head\":null,\"tail\":[]}}",
          "{\"ok\":{\"head\":1,\"tail\":[null]}}",
          "{\"err\":{\"code\":[\"E1\",\"E2\"]}}",
          "{\"err\":{\"code\":[\"E1\",\"E1\"]}}",
          "{\"err\":{\"code\":[]}}",
          "{\"err\":{\"code\":[null]}}",
          "{\"err\":{\"code\":null}}",
          "{\"err\":{}}",
          "{\"ok\":null}",
          "null",
          "{\"ok\":{\"head\":1,\"tail\":[]},\"err\":{}}",
          "{\"ok\":{\"head\":99999999999999999999,\"tail\":[]}}",
          "[",
          "",
          "\u0000ÿ");

  @Test
  void acceptOrRejectEverySeed() {
    for (String seed : SEEDS) {
      byte[] input = seed.getBytes(StandardCharsets.UTF_8);
      assertDoesNotThrow(() -> Jackson2Fuzzer.fuzzerTestOneInput(input), seed);
      assertDoesNotThrow(() -> Jackson3Fuzzer.fuzzerTestOneInput(input), seed);
    }
  }
}
