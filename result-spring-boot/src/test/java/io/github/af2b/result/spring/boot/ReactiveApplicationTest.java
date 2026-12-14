package io.github.af2b.result.spring.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/** A Spring WebFlux application on Netty that declares nothing: errors use their annotations. */
@SpringBootTest(
    classes = ReactiveApplicationTest.Application.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "spring.main.web-application-type=reactive")
class ReactiveApplicationTest {

  @SpringBootConfiguration
  @EnableAutoConfiguration
  @Import(Orders.class)
  static class Application {}

  @LocalServerPort private int port;

  @Test
  void answersTheValueWithoutDeclaringTheHandler() {
    var answer = Http.send(port, HttpMethod.GET, "/orders/" + Orders.KNOWN);
    assertEquals(HttpStatus.OK.value(), answer.status());
    assertEquals(Orders.ORDER_JSON, answer.body());

    var cancelled = Http.send(port, HttpMethod.DELETE, "/orders/" + Orders.KNOWN);
    assertEquals(HttpStatus.NO_CONTENT.value(), cancelled.status());
  }

  @Test
  void describesTheErrorByItsAnnotation() {
    var answer = Http.send(port, HttpMethod.GET, "/orders/9");
    assertEquals(HttpStatus.NOT_FOUND.value(), answer.status());
    assertTrue(
        MediaType.parseMediaType(answer.contentType())
            .isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
        answer.contentType());
    assertTrue(answer.body().contains("No such order."), answer.body());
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
}
