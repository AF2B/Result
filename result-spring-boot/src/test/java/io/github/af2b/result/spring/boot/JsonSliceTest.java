package io.github.af2b.result.spring.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.databind.json.JsonMapper;

/** A JSON slice, as an application tests its JSON, writes and reads results as it runs. */
@JsonTest
class JsonSliceTest {

  @SpringBootConfiguration
  static class Application {}

  @Autowired private JsonMapper jsonMapper;

  @Test
  void writesAResultInsideABody() {
    var lookup = new Orders.Lookup(Orders.KNOWN, Orders.find(Orders.KNOWN));
    assertEquals(Orders.FOUND_LOOKUP_JSON, jsonMapper.writeValueAsString(lookup));
  }

  @Test
  void readsAResultInsideABody() {
    var lookup = jsonMapper.readValue(Orders.FOUND_LOOKUP_JSON, Orders.Lookup.class);
    assertEquals(Orders.find(Orders.KNOWN), lookup.order());
  }
}
