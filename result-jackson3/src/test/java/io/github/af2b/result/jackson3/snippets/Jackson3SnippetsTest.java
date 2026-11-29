package io.github.af2b.result.jackson3.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.jackson3.ResultModule;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class Jackson3SnippetsTest {

  @Test
  void registersTheModule() {
    // @start region="register"
    JsonMapper mapper = JsonMapper.builder().addModule(new ResultModule()).build();
    // @end
    assertEquals("{\"err\":\"x\"}", mapper.writeValueAsString(Result.err("x")));
  }
}
