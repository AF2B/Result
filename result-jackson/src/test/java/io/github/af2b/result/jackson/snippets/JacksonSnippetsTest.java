package io.github.af2b.result.jackson.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.af2b.result.Result;
import io.github.af2b.result.jackson.ResultModule;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class JacksonSnippetsTest {

  @Test
  void registersTheModule() throws JsonProcessingException {
    // @start region="register"
    ObjectMapper mapper = new ObjectMapper().registerModule(new ResultModule());
    // @end
    assertEquals("{\"ok\":1}", mapper.writeValueAsString(Result.ok(1)));
  }
}
