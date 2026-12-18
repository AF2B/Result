package io.github.af2b.result.webflux;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.HandlerResult;
import org.springframework.web.reactive.accept.RequestedContentTypeResolver;
import org.springframework.web.reactive.config.EnableWebFlux;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class ResultResponseHandlerTest {

  private static final int KNOWN = 1;
  private static final int CLOSED = 2;
  private static final int MISSING = 3;
  private static final String ORDER_JSON = "{\"id\":1,\"item\":\"book\"}";
  private static final String TRACE_HEADER = "X-Trace";
  private static final String TRACE = "trace-1";

  private static final String PETS_JSON = "[{\"@type\":\"cat\",\"name\":\"Tom\"}]";

  record Order(int id, String item) {}

  // A polymorphic type: its type ids are written only for the type the method declares.
  @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
  sealed interface Pet {}

  @JsonTypeName("cat")
  record Cat(String name) implements Pet {}

  private static Result<List<Pet>, OrderError> pets(int id) {
    return find(id).map(order -> List.of(new Cat("Tom")));
  }

  sealed interface OrderError {
    record NotFound(int id) implements OrderError {}

    record Closed() implements OrderError {}
  }

  static ProblemDetail problem(Object error) {
    return switch (error) {
      case OrderError.NotFound(var id) ->
          ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No order " + id + ".");
      case OrderError.Closed() ->
          ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The order is closed.");
      default -> ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
    };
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

    @GetMapping("/later/orders/{id}")
    Mono<Result<Order, OrderError>> later(@PathVariable("id") int id) {
      return Mono.fromSupplier(() -> find(id));
    }

    @GetMapping("/nothing")
    Mono<Result<Order, OrderError>> nothing() {
      return Mono.empty();
    }

    @DeleteMapping("/orders/{id}")
    Mono<Result<Unit, OrderError>> cancel(@PathVariable("id") int id) {
      return Mono.just(find(id).map(order -> Unit.INSTANCE));
    }

    @PutMapping("/orders/{id}")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<Result<Order, OrderError>> replace(@PathVariable("id") int id) {
      return Mono.just(find(id));
    }

    @PostMapping("/orders/{id}/copies")
    ResponseEntity<Object> copy(@PathVariable("id") int id) {
      return ResultResponses.toResponse(
          find(id), HttpStatus.CREATED, ResultResponseHandlerTest::problem);
    }

    @GetMapping("/pets/{id}")
    Result<List<Pet>, OrderError> pets(@PathVariable("id") int id) {
      return ResultResponseHandlerTest.pets(id);
    }

    @GetMapping("/later/pets/{id}")
    Mono<Result<List<Pet>, OrderError>> petsLater(@PathVariable("id") int id) {
      return Mono.fromSupplier(() -> ResultResponseHandlerTest.pets(id));
    }

    @GetMapping("/entities/pets/{id}")
    ResponseEntity<Result<List<Pet>, OrderError>> petsEntity(@PathVariable("id") int id) {
      return ResponseEntity.ok(ResultResponseHandlerTest.pets(id));
    }

    @SuppressWarnings("rawtypes")
    @GetMapping("/raw/orders/{id}")
    Result rawOrder(@PathVariable("id") int id) {
      return find(id);
    }

    @GetMapping("/plain")
    String plain() {
      return "plain";
    }

    @PatchMapping("/orders/{id}")
    ResponseEntity<Result<Order, OrderError>> update(@PathVariable("id") int id) {
      return ResponseEntity.accepted()
          .header(TRACE_HEADER, TRACE)
          .contentType(MediaType.APPLICATION_JSON)
          .body(find(id));
    }

    @PatchMapping("/later/orders/{id}")
    Mono<ResponseEntity<Result<Order, OrderError>>> updateLater(@PathVariable("id") int id) {
      return Mono.fromSupplier(() -> update(id));
    }

    @GetMapping("/entities/plain")
    ResponseEntity<String> plainEntity() {
      return ResponseEntity.accepted().body("plain");
    }
  }

  @Configuration
  @EnableWebFlux
  static class Application {
    @Bean
    Orders orders() {
      return new Orders();
    }

    @Bean
    ResultResponseHandler resultResponseHandler(
        ServerCodecConfigurer serverCodecConfigurer,
        RequestedContentTypeResolver webFluxContentTypeResolver,
        ReactiveAdapterRegistry webFluxAdapterRegistry) {
      return new ResultResponseHandler(
          serverCodecConfigurer.getWriters(),
          webFluxContentTypeResolver,
          webFluxAdapterRegistry,
          ResultResponseHandlerTest::problem);
    }
  }

  private AnnotationConfigApplicationContext context;
  private WebTestClient client;
  private ResultResponseHandler handler;

  @BeforeEach
  void start() {
    context = new AnnotationConfigApplicationContext(Application.class);
    client = WebTestClient.bindToApplicationContext(context).build();
    handler = context.getBean(ResultResponseHandler.class);
  }

  @AfterEach
  void stop() {
    context.close();
  }

  private void expectProblem(String path, HttpStatus status, String detail) {
    var body =
        client
            .get()
            .uri(path)
            .exchange()
            .expectStatus()
            .isEqualTo(status)
            .expectHeader()
            .contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
            .expectBody(String.class)
            .returnResult()
            .getResponseBody();
    assertTrue(body != null && body.contains("\"status\":" + status.value()), body);
    assertTrue(body.contains("\"detail\":\"" + detail + "\""), body);
  }

  @Test
  void answersTheValueAsJson() {
    for (var path : List.of("/orders/1", "/later/orders/1")) {
      client
          .get()
          .uri(path)
          .exchange()
          .expectStatus()
          .isOk()
          .expectHeader()
          .contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
          .expectBody(String.class)
          .isEqualTo(ORDER_JSON);
    }
  }

  @Test
  void answersTheErrorAsAProblemDetail() {
    expectProblem("/orders/" + MISSING, HttpStatus.NOT_FOUND, "No order 3.");
    expectProblem("/later/orders/" + CLOSED, HttpStatus.CONFLICT, "The order is closed.");
  }

  @Test
  void answersTheValueWithTheStatusOfTheMethod() {
    client
        .put()
        .uri("/orders/1")
        .exchange()
        .expectStatus()
        .isCreated()
        .expectBody(String.class)
        .isEqualTo(ORDER_JSON);
    client.put().uri("/orders/" + MISSING).exchange().expectStatus().isNotFound();
  }

  @Test
  void answersNoContentForUnit() {
    client.delete().uri("/orders/1").exchange().expectStatus().isNoContent().expectBody().isEmpty();
    client.delete().uri("/orders/3").exchange().expectStatus().isNotFound();
  }

  @Test
  void anEmptyMonoFailsTheRequest() {
    client.get().uri("/nothing").exchange().expectStatus().is5xxServerError();
  }

  @Test
  void leavesOtherReturnTypesAlone() {
    client
        .get()
        .uri("/plain")
        .exchange()
        .expectStatus()
        .isOk()
        .expectBody(String.class)
        .isEqualTo("plain");
  }

  @Test
  void buildsTheSameAnswersAsAResponseEntity() {
    client
        .post()
        .uri("/orders/1/copies")
        .exchange()
        .expectStatus()
        .isCreated()
        .expectBody(String.class)
        .isEqualTo(ORDER_JSON);
    var closed = ResultResponses.toResponse(find(CLOSED), ResultResponseHandlerTest::problem);
    assertEquals(HttpStatus.CONFLICT, closed.getStatusCode());
    assertEquals(MediaType.APPLICATION_PROBLEM_JSON, closed.getHeaders().getContentType());
    var found = ResultResponses.toResponse(find(KNOWN), ResultResponseHandlerTest::problem);
    assertEquals(HttpStatus.OK, found.getStatusCode());
  }

  @Test
  void answersAResultInAResponseEntity() {
    for (var path : List.of("/orders/", "/later/orders/")) {
      client
          .patch()
          .uri(path + KNOWN)
          .exchange()
          .expectStatus()
          .isAccepted()
          .expectHeader()
          .valueEquals(TRACE_HEADER, TRACE)
          .expectBody(String.class)
          .isEqualTo(ORDER_JSON);
      client
          .patch()
          .uri(path + MISSING)
          .exchange()
          .expectStatus()
          .isNotFound()
          .expectHeader()
          .valueEquals(TRACE_HEADER, TRACE)
          .expectHeader()
          .contentType(MediaType.APPLICATION_PROBLEM_JSON);
    }
    client
        .get()
        .uri("/entities/plain")
        .exchange()
        .expectStatus()
        .isAccepted()
        .expectBody(String.class)
        .isEqualTo("plain");
  }

  @Test
  void supportsResultsAndSingleValuesOfResults() throws NoSuchMethodException {
    assertTrue(handler.supports(handlerResult("order", Result.ok(1))));
    assertTrue(handler.supports(handlerResult("later", Mono.empty())));
    assertFalse(handler.supports(handlerResult("plain", "plain")));
    assertFalse(handler.supports(handlerResult("many", Flux.empty())));
    assertFalse(handler.supports(handlerResult("names", Mono.empty())));
    assertTrue(handler.supports(handlerResult("update", ResponseEntity.ok().build())));
    assertTrue(handler.supports(handlerResult("updateLater", Mono.empty())));
    assertFalse(handler.supports(handlerResult("plainEntity", ResponseEntity.ok().build())));
    assertEquals(-1, handler.getOrder());
  }

  // Signatures that the handler must not take: many values, and a single value that is no result.
  @SuppressWarnings("UnusedMethod")
  private static Flux<Result<Order, OrderError>> many() {
    return Flux.empty();
  }

  @SuppressWarnings("UnusedMethod")
  private static Mono<String> names() {
    return Mono.empty();
  }

  private static HandlerResult handlerResult(String method, Object value)
      throws NoSuchMethodException {
    var declaring =
        switch (method) {
          case "many", "names" -> ResultResponseHandlerTest.class;
          default -> Orders.class;
        };
    var found =
        List.of("order", "later", "update", "updateLater").contains(method)
            ? declaring.getDeclaredMethod(method, int.class)
            : declaring.getDeclaredMethod(method);
    return new HandlerResult(
        new Orders(), value, new org.springframework.core.MethodParameter(found, -1));
  }

  @ResponseStatus(code = HttpStatus.NOT_FOUND, reason = "No such order.")
  record Missing() {}

  @ResponseStatus(HttpStatus.CONFLICT)
  interface Conflicting {}

  record Locked() implements Conflicting {}

  @Test
  void theMappersAnswerOnlyTheStatusOfAnError() {
    for (var status : List.of(HttpStatus.OK, HttpStatus.FOUND)) {
      var notAnError = new ErrorResponseException(status);
      assertEquals(
          HttpStatus.INTERNAL_SERVER_ERROR.value(),
          ProblemMapper.errorResponses().toProblem(notAnError).getStatus());
      assertEquals(
          HttpStatus.INTERNAL_SERVER_ERROR.value(),
          ProblemMapper.responseStatuses().toProblem(notAnError).getStatus());
    }
    var clientError = new ErrorResponseException(HttpStatus.BAD_REQUEST);
    assertSame(clientError.getBody(), ProblemMapper.errorResponses().toProblem(clientError));
    assertSame(clientError.getBody(), ProblemMapper.responseStatuses().toProblem(clientError));
    assertEquals(
        HttpStatus.INTERNAL_SERVER_ERROR.value(),
        ProblemMapper.responseStatuses().toProblem(new Accepted()).getStatus());
  }

  @ResponseStatus(HttpStatus.ACCEPTED)
  private record Accepted() {}

  @Test
  void theMappersDescribeTheErrorInAContext() {
    var spring = new ErrorResponseException(HttpStatus.GONE);
    var inContext = ErrorContext.of(spring, "loading order 9").within("closing period 2026-12");
    assertSame(spring.getBody(), ProblemMapper.errorResponses().toProblem(inContext));
    assertSame(spring.getBody(), ProblemMapper.responseStatuses().toProblem(inContext));

    var missing =
        ProblemMapper.responseStatuses()
            .toProblem(ErrorContext.of(ErrorContext.of(new Missing(), "loading"), "outer"));
    assertEquals(HttpStatus.NOT_FOUND.value(), missing.getStatus());
    assertEquals("No such order.", missing.getDetail());
    assertNull(missing.getProperties());

    var other = ProblemMapper.responseStatuses().toProblem(ErrorContext.of("anything", "loading"));
    assertEquals(HttpStatus.INTERNAL_SERVER_ERROR.value(), other.getStatus());
    assertEquals(
        HttpStatus.INTERNAL_SERVER_ERROR.value(),
        ProblemMapper.errorResponses()
            .toProblem(ErrorContext.of(new Missing(), "loading"))
            .getStatus());
  }

  @Test
  void theMappersReadSpringErrorsAndAnnotations() {
    var spring = new ErrorResponseException(HttpStatus.GONE);
    assertSame(spring.getBody(), ProblemMapper.errorResponses().toProblem(spring));
    assertEquals(
        HttpStatus.INTERNAL_SERVER_ERROR.value(),
        ProblemMapper.errorResponses().toProblem(new Missing()).getStatus());

    var mapper = ProblemMapper.responseStatuses();
    assertSame(spring.getBody(), mapper.toProblem(spring));
    var missing = mapper.toProblem(new Missing());
    assertEquals(HttpStatus.NOT_FOUND.value(), missing.getStatus());
    assertEquals("No such order.", missing.getDetail());
    var locked = mapper.toProblem(new Locked());
    assertEquals(HttpStatus.CONFLICT.value(), locked.getStatus());
    assertNull(locked.getDetail());
    var other = mapper.toProblem("anything");
    assertEquals(HttpStatus.INTERNAL_SERVER_ERROR.value(), other.getStatus());
    assertNull(other.getDetail());
  }

  @Test
  void writesTheValueAsTheMethodDeclaresIt() {
    for (var path : List.of("/pets/", "/later/pets/", "/entities/pets/")) {
      client
          .get()
          .uri(path + KNOWN)
          .exchange()
          .expectStatus()
          .isOk()
          .expectBody(String.class)
          .isEqualTo(PETS_JSON);
      expectProblem(path + MISSING, HttpStatus.NOT_FOUND, "No order " + MISSING + ".");
    }
  }

  @Test
  void writesTheValueOfARawResultAsItIs() {
    client
        .get()
        .uri("/raw/orders/" + KNOWN)
        .exchange()
        .expectStatus()
        .isOk()
        .expectBody(String.class)
        .isEqualTo(ORDER_JSON);
    expectProblem("/raw/orders/" + MISSING, HttpStatus.NOT_FOUND, "No order " + MISSING + ".");
  }
}
