package io.github.af2b.result.spring.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** A Spring MVC slice, as an application tests its controllers, answers results as it runs. */
@WebMvcTest(Orders.class)
class WebMvcSliceTest {

  @SpringBootConfiguration
  @Import(Orders.class)
  static class Application {}

  @Autowired private MockMvc mvc;

  @Test
  void answersTheValueOfASuccess() throws Exception {
    mvc.perform(get("/orders/" + Orders.KNOWN))
        .andExpect(status().isOk())
        .andExpect(
            answer -> assertEquals(Orders.ORDER_JSON, answer.getResponse().getContentAsString()));
  }

  @Test
  void answersTheProblemOfAnError() throws Exception {
    mvc.perform(get("/orders/9").accept(MediaType.TEXT_HTML))
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
  }
}
