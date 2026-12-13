package io.github.af2b.result.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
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
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

/**
 * Runs the advice inside a Spring Boot application, with its auto-configuration, its Jackson and an
 * embedded Tomcat, and calls it over HTTP as a client would.
 */
@SpringBootTest(
    classes = ResultSpringBootTest.Application.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ResultSpringBootTest {

  private static final int KNOWN = 1;
  private static final int CLOSED = 2;
  private static final int MISSING = 3;
  private static final String ORDER_JSON = "{\"id\":1,\"item\":\"book\"}";

  record Order(int id, String item) {}

  /** What the server answered, read whatever its status. */
  record Answer(int status, String contentType, String body) {}

  sealed interface OrderError {
    record NotFound(int id) implements OrderError {}

    record Closed() implements OrderError {}
  }

  private static Result<Order, OrderError> find(int id) {
    return switch (id) {
      case KNOWN -> Result.ok(new Order(id, "book"));
      case CLOSED -> Result.err(new OrderError.Closed());
      default -> Result.err(new OrderError.NotFound(id));
    };
  }

  @RestController
  static class Orders {
    @GetMapping("/orders/{id}")
    Result<Order, OrderError> order(@PathVariable("id") int id) {
      return find(id);
    }

    @GetMapping("/async/orders/{id}")
    CompletableFuture<Result<Order, OrderError>> later(@PathVariable("id") int id) {
      return CompletableFuture.supplyAsync(() -> find(id));
    }

    @DeleteMapping("/orders/{id}")
    Result<Unit, OrderError> cancel(@PathVariable("id") int id) {
      return find(id).map(order -> Unit.INSTANCE);
    }

    @PostMapping("/orders/{id}/copies")
    ResponseEntity<?> copy(@PathVariable("id") int id) {
      return ResultResponses.toResponse(find(id), HttpStatus.CREATED, Application::problem);
    }
  }

  @SpringBootConfiguration
  @EnableAutoConfiguration
  @Import(Orders.class)
  static class Application {

    static ProblemDetail problem(Object error) {
      return switch (error) {
        case OrderError.NotFound(var id) ->
            ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No order " + id + ".");
        case OrderError.Closed() ->
            ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The order is closed.");
        default -> ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
      };
    }

    @Bean
    static ResultResponseAdvice resultResponseAdvice() {
      return new ResultResponseAdvice(Application::problem);
    }
  }

  @LocalServerPort private int port;

  private Answer send(HttpMethod method, String path) {
    return send(method, path, MediaType.APPLICATION_JSON);
  }

  private Answer send(HttpMethod method, String path, MediaType accepted) {
    return RestClient.create("http://localhost:" + port)
        .method(method)
        .uri(path)
        .accept(accepted)
        .exchange((request, response) -> {
          try (var body = response.getBody()) {
            return new Answer(
                response.getStatusCode().value(),
                String.valueOf(response.getHeaders().getContentType()),
                new String(body.readAllBytes(), StandardCharsets.UTF_8));
          }
        });
  }

  private static void assertProblem(Answer answer, HttpStatus status, String detail) {
    assertEquals(status.value(), answer.status());
    assertTrue(
        MediaType.parseMediaType(answer.contentType())
            .isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
        answer.contentType());
    assertTrue(answer.body().contains("\"status\":" + status.value()), answer.body());
    assertTrue(answer.body().contains("\"detail\":\"" + detail + "\""), answer.body());
  }

  @Test
  void answersTheValueAsJson() {
    var answer = send(HttpMethod.GET, "/orders/" + KNOWN);

    assertEquals(HttpStatus.OK.value(), answer.status());
    assertTrue(
        MediaType.parseMediaType(answer.contentType()).isCompatibleWith(MediaType.APPLICATION_JSON),
        answer.contentType());
    assertEquals(ORDER_JSON, answer.body());
  }

  @Test
  void answersTheErrorAsAProblemDetail() {
    assertProblem(send(HttpMethod.GET, "/orders/" + MISSING), HttpStatus.NOT_FOUND, "No order 3.");
    assertProblem(
        send(HttpMethod.GET, "/orders/" + CLOSED), HttpStatus.CONFLICT, "The order is closed.");
  }

  @Test
  void answersTheErrorAsAProblemDetailToABrowser() {
    assertProblem(
        send(HttpMethod.GET, "/orders/" + MISSING, MediaType.TEXT_HTML),
        HttpStatus.NOT_FOUND,
        "No order 3.");
    assertProblem(
        send(HttpMethod.GET, "/async/orders/" + MISSING, MediaType.TEXT_HTML),
        HttpStatus.NOT_FOUND,
        "No order 3.");
  }

  @Test
  void answersNoContentForUnit() {
    var answer = send(HttpMethod.DELETE, "/orders/" + KNOWN);

    assertEquals(HttpStatus.NO_CONTENT.value(), answer.status());
    assertEquals("", answer.body());
  }

  @Test
  void answersAResultCompletedLater() {
    var found = send(HttpMethod.GET, "/async/orders/" + KNOWN);
    assertEquals(HttpStatus.OK.value(), found.status());
    assertEquals(ORDER_JSON, found.body());

    assertProblem(
        send(HttpMethod.GET, "/async/orders/" + MISSING), HttpStatus.NOT_FOUND, "No order 3.");
  }

  @Test
  void buildsTheSameAnswersAsAResponseEntity() {
    var created = send(HttpMethod.POST, "/orders/" + KNOWN + "/copies");
    assertEquals(HttpStatus.CREATED.value(), created.status());
    assertEquals(ORDER_JSON, created.body());

    assertProblem(
        send(HttpMethod.POST, "/orders/" + CLOSED + "/copies"),
        HttpStatus.CONFLICT,
        "The order is closed.");
  }
}
