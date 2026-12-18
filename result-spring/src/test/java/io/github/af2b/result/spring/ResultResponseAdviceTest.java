package io.github.af2b.result.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

class ResultResponseAdviceTest {

  private static final int KNOWN = 1;
  private static final String CLOSED_DETAIL = "The order is closed.";
  private static final String ORDER_JSON = "{\"id\":1,\"item\":\"book\"}";
  private static final String TRACE_HEADER = "X-Trace";
  private static final String TRACE = "trace-1";

  record Order(int id, String item) {}

  sealed interface OrderError {
    record NotFound(int id) implements OrderError {}

    record Closed() implements OrderError {}
  }

  private static final ProblemMapper<OrderError> ORDER_PROBLEMS =
      error ->
          switch (error) {
            case OrderError.NotFound(var id) ->
                ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No order " + id + ".");
            case OrderError.Closed() ->
                ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, CLOSED_DETAIL);
          };

  private static Result<Order, OrderError> find(int id) {
    return switch (id) {
      case KNOWN -> Result.ok(new Order(id, "book"));
      case 2 -> Result.err(new OrderError.Closed());
      default -> Result.err(new OrderError.NotFound(id));
    };
  }

  @RestController
  static class Orders {
    @GetMapping("/orders/{id}")
    Result<Order, OrderError> order(@PathVariable("id") int id) {
      return find(id);
    }

    @DeleteMapping("/orders/{id}")
    Result<Unit, OrderError> cancel(@PathVariable("id") int id) {
      return find(id).map(order -> Unit.INSTANCE);
    }

    @PutMapping("/orders/{id}")
    @ResponseStatus(HttpStatus.CREATED)
    Result<Order, OrderError> replace(@PathVariable("id") int id) {
      return find(id);
    }

    @PostMapping("/orders/{id}")
    ResponseEntity<Object> copy(@PathVariable("id") int id) {
      return ResultResponses.toResponse(find(id), HttpStatus.CREATED, ORDER_PROBLEMS);
    }

    @GetMapping("/spring/{id}")
    Result<Order, ErrorResponseException> spring(@PathVariable("id") int id) {
      return find(id).mapError(error -> new ErrorResponseException(HttpStatus.GONE));
    }

    @GetMapping("/opaque")
    Result<Order, String> opaque() {
      return Result.err("internal detail");
    }

    @GetMapping("/plain")
    String plain() {
      return "plain";
    }

    @PatchMapping("/orders/{id}")
    ResponseEntity<Result<Order, OrderError>> update(@PathVariable("id") int id) {
      return ResponseEntity.accepted().header(TRACE_HEADER, TRACE).body(find(id));
    }

    @GetMapping("/entities/plain")
    ResponseEntity<String> plainEntity() {
      return ResponseEntity.accepted().body("plain");
    }
  }

  // Compares the whole body; the matchers of Spring for it need Hamcrest.
  private static ResultMatcher body(String expected) {
    return result -> assertEquals(expected, result.getResponse().getContentAsString());
  }

  private static MockMvc mvc(ResultResponseAdvice advice) {
    return MockMvcBuilders.standaloneSetup(new Orders()).setControllerAdvice(advice).build();
  }

  private static MockMvc mapped() {
    return mvc(new ResultResponseAdvice(error -> ORDER_PROBLEMS.toProblem((OrderError) error)));
  }

  @Test
  void answersTheValueOfASuccess() throws Exception {
    mapped()
        .perform(get("/orders/1"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(body(ORDER_JSON));
  }

  @Test
  void answersTheProblemOfAFailure() throws Exception {
    var missing =
        mapped()
            .perform(get("/orders/9"))
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andReturn();
    assertTrue(missing.getResponse().getContentAsString().contains("\"status\":404"));
    var closed = mapped().perform(get("/orders/2")).andExpect(status().isConflict()).andReturn();
    assertTrue(closed.getResponse().getContentAsString().contains(CLOSED_DETAIL));
  }

  @Test
  void answersNoContentForUnit() throws Exception {
    mapped().perform(delete("/orders/1")).andExpect(status().isNoContent()).andExpect(body(""));
  }

  @Test
  void leavesOtherBodiesAlone() throws Exception {
    mapped().perform(get("/plain")).andExpect(status().isOk()).andExpect(body("plain"));
  }

  @Test
  void defaultsToTheBodyOfSpringErrors() throws Exception {
    var defaults = mvc(new ResultResponseAdvice());
    defaults
        .perform(get("/spring/9"))
        .andExpect(status().isGone())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    var opaque =
        defaults.perform(get("/opaque")).andExpect(status().isInternalServerError()).andReturn();
    assertFalse(opaque.getResponse().getContentAsString().contains("internal detail"));
  }

  @Test
  void answersAResultInAResponseEntity() throws Exception {
    mapped()
        .perform(patch("/orders/1"))
        .andExpect(status().isAccepted())
        .andExpect(result -> assertEquals(TRACE, result.getResponse().getHeader(TRACE_HEADER)))
        .andExpect(body(ORDER_JSON));
    var missing =
        mapped()
            .perform(patch("/orders/9"))
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andReturn();
    assertTrue(missing.getResponse().getContentAsString().contains("\"status\":404"));
    mapped()
        .perform(get("/entities/plain"))
        .andExpect(status().isAccepted())
        .andExpect(body("plain"));
  }

  @Test
  void answersTheValueWithTheStatusOfTheMethod() throws Exception {
    mapped().perform(put("/orders/1")).andExpect(status().isCreated()).andExpect(body(ORDER_JSON));
    mapped().perform(put("/orders/9")).andExpect(status().isNotFound());
  }

  @Test
  void buildsResponseEntities() throws Exception {
    mapped().perform(post("/orders/1")).andExpect(status().isCreated()).andExpect(body(ORDER_JSON));
    mapped()
        .perform(post("/orders/9"))
        .andExpect(status().isNotFound())
        .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
  }

  @Test
  void entitiesFollowTheResult() {
    var found = ResultResponses.toResponse(find(KNOWN), ORDER_PROBLEMS);
    assertEquals(HttpStatus.OK, found.getStatusCode());
    assertEquals(new Order(KNOWN, "book"), found.getBody());

    var cancelled = ResultResponses.toResponse(Result.<OrderError>ok(), ORDER_PROBLEMS);
    assertEquals(HttpStatus.NO_CONTENT, cancelled.getStatusCode());
    assertNull(cancelled.getBody());

    var missing = ResultResponses.toResponse(find(9), ORDER_PROBLEMS);
    assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode());
    assertEquals(MediaType.APPLICATION_PROBLEM_JSON, missing.getHeaders().getContentType());
  }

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
  void theDefaultMapperUsesTheBodyOfSpringErrors() {
    var spring = new ErrorResponseException(HttpStatus.GONE);
    assertSame(spring.getBody(), ProblemMapper.errorResponses().toProblem(spring));
    assertEquals(
        HttpStatus.INTERNAL_SERVER_ERROR.value(),
        ProblemMapper.errorResponses().toProblem("anything").getStatus());
  }

  @ResponseStatus(code = HttpStatus.NOT_FOUND, reason = "No such order.")
  record Missing() {}

  @ResponseStatus(HttpStatus.CONFLICT)
  interface Conflicting {}

  record Locked() implements Conflicting {}

  @Test
  void theAnnotatedMapperReadsTheDeclarationOfTheError() {
    var mapper = ProblemMapper.responseStatuses();
    var spring = new ErrorResponseException(HttpStatus.GONE);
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
  void supportsOnlyMethodsReturningAResult() throws NoSuchMethodException {
    var advice = new ResultResponseAdvice();
    var order = new MethodParameter(Orders.class.getDeclaredMethod("order", int.class), -1);
    var plain = new MethodParameter(Orders.class.getDeclaredMethod("plain"), -1);
    assertTrue(advice.supports(order, JacksonJsonHttpMessageConverter.class));
    assertFalse(advice.supports(plain, JacksonJsonHttpMessageConverter.class));
  }

  // A method declared to return a result may still return null.
  @Test
  void passesOtherBodiesThrough() throws NoSuchMethodException {
    var order = new MethodParameter(Orders.class.getDeclaredMethod("order", int.class), -1);
    var response = new ServletServerHttpResponse(new MockHttpServletResponse());
    var request = new ServletServerHttpRequest(new MockHttpServletRequest());
    Object body = "plain";
    assertSame(
        body,
        new ResultResponseAdvice()
            .beforeBodyWrite(
                body,
                order,
                MediaType.APPLICATION_JSON,
                JacksonJsonHttpMessageConverter.class,
                request,
                response));
  }

  @Test
  void announcesAProblemAsJsonOnlyWhenWrittenAsJson() throws NoSuchMethodException {
    var order = new MethodParameter(Orders.class.getDeclaredMethod("order", int.class), -1);
    var request = new ServletServerHttpRequest(new MockHttpServletRequest());
    var asXml = new ServletServerHttpResponse(new MockHttpServletResponse());
    var asJson = new ServletServerHttpResponse(new MockHttpServletResponse());
    var advice = new ResultResponseAdvice();
    Object missing = Result.err("missing");

    advice.beforeBodyWrite(
        missing,
        order,
        MediaType.APPLICATION_XML,
        JacksonJsonHttpMessageConverter.class,
        request,
        asXml);
    advice.beforeBodyWrite(
        missing,
        order,
        MediaType.APPLICATION_JSON,
        JacksonJsonHttpMessageConverter.class,
        request,
        asJson);

    assertNull(asXml.getHeaders().getContentType());
    assertEquals(MediaType.APPLICATION_PROBLEM_JSON, asJson.getHeaders().getContentType());
  }

  @Test
  void rejectsNull() {
    assertThrows(NullPointerException.class, () -> new ResultResponseAdvice(null));
    assertThrows(
        NullPointerException.class, () -> ResultResponses.toResponse(null, ORDER_PROBLEMS));
    assertThrows(
        NullPointerException.class,
        () -> ResultResponses.toResponse(find(KNOWN), null, ORDER_PROBLEMS));
    assertThrows(
        NullPointerException.class,
        () -> ResultResponses.toResponse(find(KNOWN), HttpStatus.OK, null));
    assertThrows(
        NullPointerException.class,
        () -> ResultResponses.toResponse(find(9), HttpStatus.OK, error -> null));
  }
}
