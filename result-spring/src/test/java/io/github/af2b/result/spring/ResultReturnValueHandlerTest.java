package io.github.af2b.result.spring;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.RequestEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.jndi.support.SimpleJndiBeanFactory;
import org.springframework.mock.web.MockServletContext;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.method.support.HandlerMethodReturnValueHandler;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;

/** Runs the advice in an application context, where it answers results before Spring writes. */
class ResultReturnValueHandlerTest {

  private static final int KNOWN = 1;
  private static final int CLOSED = 2;
  private static final String ORDER_JSON = "{\"id\":1,\"item\":\"book\"}";
  private static final String TRACE_HEADER = "X-Trace";
  private static final String TRACE = "trace-1";
  private static final byte[] BYTES = {1, 2, 3};

  record Order(int id, String item) {}

  @JsonTypeInfo(use = JsonTypeInfo.Id.NAME)
  sealed interface Pet permits Cat {}

  @JsonTypeName("cat")
  record Cat(String name) implements Pet {}

  private static final String PETS_JSON = "[{\"@type\":\"cat\",\"name\":\"Tom\"}]";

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

    @GetMapping(path = "/names/{id}", produces = MediaType.TEXT_PLAIN_VALUE)
    Result<String, OrderError> name(@PathVariable("id") int id) {
      return find(id).map(Order::item);
    }

    @GetMapping("/files/{id}")
    Result<byte[], OrderError> file(@PathVariable("id") int id) {
      return find(id).map(order -> BYTES.clone());
    }

    @GetMapping("/orders")
    Result<List<Order>, OrderError> orders() {
      return find(KNOWN).map(List::of);
    }

    @GetMapping("/pets/{id}")
    Result<List<Pet>, OrderError> pets(@PathVariable("id") int id) {
      return ResultReturnValueHandlerTest.pets(id);
    }

    @GetMapping("/entities/pets/{id}")
    ResponseEntity<Result<List<Pet>, OrderError>> petEntity(@PathVariable("id") int id) {
      return ResponseEntity.ok(ResultReturnValueHandlerTest.pets(id));
    }

    @GetMapping("/nested")
    Result<Result<Order, OrderError>, OrderError> nested() {
      return Result.ok(find(CLOSED));
    }

    @GetMapping("/nothing")
    Result<Order, OrderError> nothing() {
      return null;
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

    @PatchMapping("/orders/{id}")
    ResponseEntity<Result<Order, OrderError>> update(@PathVariable("id") int id) {
      return ResponseEntity.accepted()
          .header(TRACE_HEADER, TRACE)
          .contentType(MediaType.APPLICATION_JSON)
          .body(find(id));
    }

    @PostMapping("/orders/{id}")
    @ResponseStatus(HttpStatus.CREATED)
    ResponseEntity<?> copy(@PathVariable("id") int id) {
      return ResponseEntity.ok().header(TRACE_HEADER, TRACE).body(find(id));
    }

    @GetMapping("/entities/plain")
    ResponseEntity<String> plainEntity() {
      return ResponseEntity.accepted().body("plain");
    }
  }

  @Controller
  static class Pages {
    @GetMapping("/pages/order")
    @ResponseBody
    Result<Order, OrderError> order() {
      return find(KNOWN);
    }

    @GetMapping("/pages/view")
    Result<Order, OrderError> view() {
      return find(KNOWN);
    }
  }

  @Configuration
  @EnableWebMvc
  static class Application {
    @Bean
    Orders orders() {
      return new Orders();
    }

    @Bean
    Pages pages() {
      return new Pages();
    }

    @Bean
    ResultResponseAdvice resultResponseAdvice() {
      return new ResultResponseAdvice(ResultReturnValueHandlerTest::problem);
    }

    @Bean
    ResultResponseAdvice otherAdvice() {
      return new ResultResponseAdvice();
    }
  }

  private AnnotationConfigWebApplicationContext context;
  private MockMvc mvc;

  @BeforeEach
  void start() {
    context = new AnnotationConfigWebApplicationContext();
    context.setServletContext(new MockServletContext());
    context.register(Application.class);
    context.refresh();
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  @AfterEach
  void stop() {
    context.close();
  }

  // Compares the whole body; the matchers of Spring for it need Hamcrest.
  private static ResultMatcher body(String expected) {
    return result -> assertEquals(expected, result.getResponse().getContentAsString());
  }

  private static ResultMatcher problemOf(HttpStatus status) {
    return result -> {
      assertEquals(status.value(), result.getResponse().getStatus());
      assertEquals(
          MediaType.APPLICATION_PROBLEM_JSON,
          MediaType.parseMediaType(result.getResponse().getContentType()));
      assertTrue(
          result.getResponse().getContentAsString().contains("\"status\":" + status.value()),
          result.getResponse().getContentAsString());
    };
  }

  @Test
  void installsTheHandlerOnceInFront() {
    List<HandlerMethodReturnValueHandler> handlers =
        context.getBean(RequestMappingHandlerAdapter.class).getReturnValueHandlers();
    assertTrue(handlers.getFirst() instanceof ResultReturnValueHandler);
    assertEquals(1, handlers.stream().filter(ResultReturnValueHandler.class::isInstance).count());
  }

  @Test
  void answersTheValueOfASuccess() throws Exception {
    mvc.perform(get("/orders/1"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(body(ORDER_JSON));
    mvc.perform(get("/orders")).andExpect(status().isOk()).andExpect(body("[" + ORDER_JSON + "]"));
  }

  @Test
  void writesTheValueAsTheMethodDeclaresIt() throws Exception {
    mvc.perform(get("/pets/1")).andExpect(status().isOk()).andExpect(body(PETS_JSON));
    mvc.perform(get("/entities/pets/1")).andExpect(status().isOk()).andExpect(body(PETS_JSON));
    mvc.perform(get("/pets/9")).andExpect(problemOf(HttpStatus.NOT_FOUND));
    mvc.perform(get("/entities/pets/9")).andExpect(problemOf(HttpStatus.NOT_FOUND));
  }

  @Test
  void answersAProblemToAClientThatAcceptsNoJson() throws Exception {
    mvc.perform(get("/orders/9").accept(MediaType.TEXT_HTML))
        .andExpect(problemOf(HttpStatus.NOT_FOUND));
    mvc.perform(get("/orders/2").accept(MediaType.TEXT_PLAIN))
        .andExpect(problemOf(HttpStatus.CONFLICT));
    mvc.perform(get("/orders/9").accept(MediaType.APPLICATION_JSON))
        .andExpect(problemOf(HttpStatus.NOT_FOUND));
  }

  @Test
  void writesTheValueInTheTypeTheMethodProduces() throws Exception {
    mvc.perform(get("/names/1"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
        .andExpect(body("book"));
    mvc.perform(get("/names/9")).andExpect(problemOf(HttpStatus.NOT_FOUND));
  }

  @Test
  void writesBytesAsThemselves() throws Exception {
    var answer = mvc.perform(get("/files/1")).andExpect(status().isOk()).andReturn();
    assertArrayEquals(BYTES, answer.getResponse().getContentAsByteArray());
  }

  @Test
  void answersNoContentForUnit() throws Exception {
    mvc.perform(delete("/orders/1")).andExpect(status().isNoContent()).andExpect(body(""));
    mvc.perform(delete("/orders/9")).andExpect(problemOf(HttpStatus.NOT_FOUND));
  }

  @Test
  void answersTheValueWithTheStatusOfTheMethod() throws Exception {
    mvc.perform(put("/orders/1")).andExpect(status().isCreated()).andExpect(body(ORDER_JSON));
    mvc.perform(put("/orders/9")).andExpect(problemOf(HttpStatus.NOT_FOUND));
  }

  @Test
  void answersAResultInAResponseEntity() throws Exception {
    mvc.perform(patch("/orders/1"))
        .andExpect(status().isAccepted())
        .andExpect(result -> assertEquals(TRACE, result.getResponse().getHeader(TRACE_HEADER)))
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(body(ORDER_JSON));
    mvc.perform(patch("/orders/9"))
        .andExpect(problemOf(HttpStatus.NOT_FOUND))
        .andExpect(result -> assertEquals(TRACE, result.getResponse().getHeader(TRACE_HEADER)));
    mvc.perform(post("/orders/1"))
        .andExpect(status().isOk())
        .andExpect(result -> assertEquals(TRACE, result.getResponse().getHeader(TRACE_HEADER)))
        .andExpect(body(ORDER_JSON));
    mvc.perform(post("/orders/2").accept(MediaType.TEXT_HTML))
        .andExpect(problemOf(HttpStatus.CONFLICT));
    mvc.perform(get("/entities/plain")).andExpect(status().isAccepted()).andExpect(body("plain"));
  }

  @Test
  void answersOnlyTheOuterResult() throws Exception {
    mvc.perform(get("/nested"))
        .andExpect(status().isOk())
        .andExpect(body("{\"error\":{},\"err\":true,\"ok\":false}"));
  }

  @Test
  void answersNothingForNull() throws Exception {
    mvc.perform(get("/nothing")).andExpect(status().isOk()).andExpect(body(""));
  }

  @Test
  void answersTheResultOfAResponseBodyMethodOfAController() throws Exception {
    mvc.perform(get("/pages/order")).andExpect(status().isOk()).andExpect(body(ORDER_JSON));
  }

  @Test
  void supportsResultsWrittenAsBodiesAndEntities() throws NoSuchMethodException {
    var handler =
        (ResultReturnValueHandler)
            context.getBean(RequestMappingHandlerAdapter.class).getReturnValueHandlers().getFirst();
    assertTrue(handler.supportsReturnType(returnOf(Orders.class, "order", int.class)));
    assertTrue(handler.supportsReturnType(returnOf(Pages.class, "order")));
    assertFalse(handler.supportsReturnType(returnOf(Pages.class, "view")));
    assertTrue(handler.supportsReturnType(returnOf(Orders.class, "plainEntity")));
    assertFalse(handler.supportsReturnType(returnOf(Requests.class, "request")));
  }

  static class Requests {
    RequestEntity<Void> request() {
      return RequestEntity.get("/").build();
    }
  }

  private static MethodParameter returnOf(Class<?> type, String name, Class<?>... parameters)
      throws NoSuchMethodException {
    return new MethodParameter(type.getDeclaredMethod(name, parameters), -1);
  }

  @Test
  void anAnsweredParameterReadsAsTheEntityOfTheBody() throws NoSuchMethodException {
    var original = returnOf(Orders.class, "replace", int.class);
    var answered =
        new ResultReturnValueHandler.AnsweredParameter(
            original, ResolvableType.forClass(Order.class));
    var copy = answered.clone();

    assertSame(ResponseEntity.class, copy.getParameterType());
    assertEquals(
        ResolvableType.forClassWithGenerics(ResponseEntity.class, Order.class).getType(),
        copy.getGenericParameterType());
    assertTrue(copy.hasMethodAnnotation(ResponseStatus.class));
    assertFalse(
        new ResultResponseAdvice().supports(answered, JacksonJsonHttpMessageConverter.class));
  }

  @Test
  void leavesAdaptersItCannotServeAlone() {
    var unready = new RequestMappingHandlerAdapter();
    var withoutEntities = new RequestMappingHandlerAdapter();
    HandlerMethodReturnValueHandler other = new Nothing();
    withoutEntities.setReturnValueHandlers(List.of(other));
    var beans = new DefaultListableBeanFactory();
    beans.registerSingleton("unready", unready);
    beans.registerSingleton("withoutEntities", withoutEntities);
    var advice = new ResultResponseAdvice();
    advice.setBeanFactory(beans);

    advice.afterSingletonsInstantiated();

    assertNull(unready.getReturnValueHandlers());
    assertEquals(List.of(other), withoutEntities.getReturnValueHandlers());
  }

  @Test
  void needsAListableBeanFactory() {
    var adapter = context.getBean(RequestMappingHandlerAdapter.class);
    var before = adapter.getReturnValueHandlers();
    var advice = new ResultResponseAdvice();

    advice.afterSingletonsInstantiated();
    // A bean factory that cannot list its beans.
    advice.setBeanFactory(new SimpleJndiBeanFactory());
    advice.afterSingletonsInstantiated();

    assertEquals(before, adapter.getReturnValueHandlers());
  }

  static final class Nothing implements HandlerMethodReturnValueHandler {
    @Override
    public boolean supportsReturnType(MethodParameter returnType) {
      return false;
    }

    @Override
    public void handleReturnValue(
        @Nullable Object returnValue,
        MethodParameter returnType,
        ModelAndViewContainer mavContainer,
        NativeWebRequest webRequest) {
      throw new UnsupportedOperationException();
    }
  }
}
