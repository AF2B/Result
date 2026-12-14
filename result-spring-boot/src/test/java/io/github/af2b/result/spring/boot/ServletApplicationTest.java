package io.github.af2b.result.spring.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.spring.ProblemMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import tools.jackson.databind.json.JsonMapper;

/** A Spring MVC application that declares nothing but a mapper, with springdoc. */
@SpringBootTest(
    classes = ServletApplicationTest.Application.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServletApplicationTest {

  static final String CLOSED_DETAIL = "Closed by the mapper bean.";

  @SpringBootConfiguration
  @EnableAutoConfiguration
  @Import(Orders.class)
  static class Application {
    @Bean
    ProblemMapper<Object> problems() {
      return error ->
          switch (error) {
            case Orders.OrderError.Closed() ->
                ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, CLOSED_DETAIL);
            default -> ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
          };
    }
  }

  @LocalServerPort private int port;

  @Autowired private JsonMapper jsonMapper;

  @Test
  void answersTheValueWithoutDeclaringTheAdvice() {
    var answer = Http.send(port, HttpMethod.GET, "/orders/" + Orders.KNOWN);
    assertEquals(HttpStatus.OK.value(), answer.status());
    assertEquals(Orders.ORDER_JSON, answer.body());

    var cancelled = Http.send(port, HttpMethod.DELETE, "/orders/" + Orders.KNOWN);
    assertEquals(HttpStatus.NO_CONTENT.value(), cancelled.status());
  }

  @Test
  void describesTheErrorWithTheMapperBean() {
    var answer = Http.send(port, HttpMethod.GET, "/orders/" + Orders.CLOSED);
    assertEquals(HttpStatus.CONFLICT.value(), answer.status());
    assertTrue(
        MediaType.parseMediaType(answer.contentType())
            .isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
        answer.contentType());
    assertTrue(answer.body().contains(CLOSED_DETAIL), answer.body());
  }

  @Test
  void documentsTheValueInsteadOfTheResult() {
    var answer = Http.send(port, HttpMethod.GET, "/v3/api-docs");
    assertEquals(HttpStatus.OK.value(), answer.status(), answer.body());
    assertTrue(answer.body().contains("\"#/components/schemas/Order\""), answer.body());
    assertFalse(answer.body().contains("\"#/components/schemas/Result"), answer.body());
  }

  @Test
  void writesAResultInsideABodyWithTheJsonModule() {
    var found = Http.send(port, HttpMethod.GET, "/lookups/" + Orders.KNOWN);
    assertEquals(HttpStatus.OK.value(), found.status());
    assertEquals(Orders.FOUND_LOOKUP_JSON, found.body());

    var closed = Http.send(port, HttpMethod.GET, "/lookups/" + Orders.CLOSED);
    assertEquals(HttpStatus.OK.value(), closed.status());
    assertEquals(Orders.CLOSED_LOOKUP_JSON, closed.body());
  }

  @Test
  void readsAResultWithTheMapperOfTheApplication() {
    var lookup = jsonMapper.readValue(Orders.FOUND_LOOKUP_JSON, Orders.Lookup.class);
    assertEquals(Orders.find(Orders.KNOWN), lookup.order());
  }
}
