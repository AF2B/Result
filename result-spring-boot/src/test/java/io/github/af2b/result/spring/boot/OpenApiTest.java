package io.github.af2b.result.spring.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The OpenAPI document of methods that answer with results, as springdoc writes it. */
@SpringBootTest(
    classes = OpenApiTest.Application.class,
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OpenApiTest {

  private static final String OK = "200";
  private static final String NO_CONTENT = "204";

  @SpringBootConfiguration
  @EnableAutoConfiguration
  @Import(Documented.class)
  static class Application {}

  @RestController
  static class Documented {
    @GetMapping("/value")
    Result<Orders.Order, String> value() {
      return Result.ok(new Orders.Order(Orders.KNOWN, "book"));
    }

    @GetMapping("/unit")
    Result<Unit, String> unit() {
      return Result.ok(Unit.INSTANCE);
    }

    @GetMapping("/accepted")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Result<Unit, String> accepted() {
      return unit();
    }

    @GetMapping("/entity")
    ResponseEntity<Result<Unit, String>> entity() {
      return ResponseEntity.ok(unit());
    }

    @GetMapping("/future")
    CompletableFuture<Result<Unit, String>> future() {
      return CompletableFuture.completedFuture(unit());
    }

    @GetMapping("/mono")
    Mono<Result<Unit, String>> mono() {
      return Mono.just(unit());
    }

    @GetMapping("/plain")
    Unit plain() {
      return Unit.INSTANCE;
    }

    @GetMapping("/many")
    List<Result<Unit, String>> many() {
      return List.of(unit());
    }
  }

  @LocalServerPort private int port;

  private JsonNode responses(String path) {
    var docs = Http.send(port, HttpMethod.GET, "/v3/api-docs");
    assertEquals(HttpStatus.OK.value(), docs.status(), docs.body());
    return JsonMapper.shared()
        .readTree(docs.body())
        .at("/paths/" + path.replace("/", "~1") + "/get/responses");
  }

  @Test
  void documentsNoContentForUnit() {
    for (var path : List.of("/unit", "/accepted", "/entity", "/future", "/mono")) {
      var responses = responses(path);
      assertEquals(List.of(NO_CONTENT), List.copyOf(responses.propertyNames()), path);
      assertEquals("No Content", responses.at("/204/description").asString(), path);
      assertTrue(responses.at("/204/content").isMissingNode(), path);
    }
  }

  @Test
  void keepsTheDocumentationOfOtherAnswers() {
    assertEquals(
        "#/components/schemas/Order",
        responses("/value").at("/200/content/*~1*/schema/$ref").asString());
    assertEquals(List.of(OK), List.copyOf(responses("/plain").propertyNames()));
    assertEquals(List.of(OK), List.copyOf(responses("/many").propertyNames()));
  }
}
