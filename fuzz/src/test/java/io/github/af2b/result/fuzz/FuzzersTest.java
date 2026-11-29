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
          "{\"ok\":[1,2,3]}",
          "{\"err\":{\"code\":\"E1\"}}",
          "{\"ok\":[]}",
          "{\"err\":{}}",
          "{\"ok\":null}",
          "null",
          "{\"ok\":[1],\"err\":{}}",
          "{\"ok\":[99999999999999999999]}",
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
