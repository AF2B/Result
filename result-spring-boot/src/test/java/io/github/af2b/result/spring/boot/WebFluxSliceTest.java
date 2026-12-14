package io.github.af2b.result.spring.boot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

/** A Spring WebFlux slice, as an application tests its controllers, answers results as it runs. */
@WebFluxTest(Orders.class)
class WebFluxSliceTest {

  @SpringBootConfiguration
  @Import(Orders.class)
  static class Application {}

  @Autowired private WebTestClient client;

  @Test
  void answersTheValueOfASuccess() {
    client
        .get()
        .uri("/orders/" + Orders.KNOWN)
        .exchange()
        .expectStatus()
        .isOk()
        .expectBody(String.class)
        .isEqualTo(Orders.ORDER_JSON);
  }

  @Test
  void answersTheProblemOfAnError() {
    client
        .get()
        .uri("/orders/9")
        .exchange()
        .expectStatus()
        .isNotFound()
        .expectHeader()
        .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
  }
}
