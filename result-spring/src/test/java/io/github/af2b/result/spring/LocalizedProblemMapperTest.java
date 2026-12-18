package io.github.af2b.result.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import java.net.URI;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

class LocalizedProblemMapperTest {

  private static final Locale PORTUGUESE = Locale.forLanguageTag("pt-BR");

  sealed interface OrderError {
    record Closed(int id) implements OrderError {}

    record Late() implements OrderError {}
  }

  private static final ProblemMapper<OrderError> ORDERS =
      error ->
          switch (error) {
            case OrderError.Closed closed ->
                ProblemDetail.forStatusAndDetail(
                    HttpStatus.CONFLICT, "The order " + closed.id() + " is closed.");
            case OrderError.Late() -> ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_CONTENT);
          };

  private static final String CLOSED = OrderError.Closed.class.getName();

  private static StaticMessageSource messages() {
    var messages = new StaticMessageSource();
    messages.addMessage("problemDetail.title." + CLOSED, PORTUGUESE, "Pedido fechado");
    messages.addMessage("problemDetail." + CLOSED, PORTUGUESE, "O pedido {0} está fechado.");
    messages.addMessage("problemDetail.title." + CLOSED, Locale.ENGLISH, "Closed order");
    return messages;
  }

  @AfterEach
  void resetLocale() {
    LocaleContextHolder.resetLocaleContext();
  }

  @Test
  void translatesTheTitleAndTheDetailInTheLocaleOfTheRequest() {
    LocaleContextHolder.setLocale(PORTUGUESE);
    var problem =
        ORDERS
            .localized(messages(), error -> new Object[] {((OrderError.Closed) error).id()})
            .toProblem(new OrderError.Closed(7));
    assertEquals("Pedido fechado", problem.getTitle());
    assertEquals("O pedido 7 está fechado.", problem.getDetail());
    assertEquals(HttpStatus.CONFLICT.value(), problem.getStatus());
  }

  @Test
  void anErrorInAContextTakesTheMessagesOfTheErrorItWraps() {
    LocaleContextHolder.setLocale(PORTUGUESE);
    ProblemMapper<ErrorContext<OrderError>> inContext =
        context -> ORDERS.toProblem(context.error());
    var problem =
        inContext
            .localized(
                messages(), context -> new Object[] {((OrderError.Closed) context.error()).id()})
            .toProblem(
                ErrorContext.<OrderError>of(new OrderError.Closed(7), "closing")
                    .within("checkout"));
    assertEquals("Pedido fechado", problem.getTitle());
    assertEquals("O pedido 7 está fechado.", problem.getDetail());
  }

  @Test
  void keepsWhatHasNoMessage() {
    LocaleContextHolder.setLocale(Locale.ENGLISH);
    var closed = ORDERS.localized(messages()).toProblem(new OrderError.Closed(7));
    assertEquals("Closed order", closed.getTitle());
    assertEquals("The order 7 is closed.", closed.getDetail());
    var late = ORDERS.localized(messages()).toProblem(new OrderError.Late());
    assertEquals(ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_CONTENT), late);
  }

  @Test
  void withoutArgumentsTheDetailIsTheMessageAsItIs() {
    LocaleContextHolder.setLocale(PORTUGUESE);
    var problem = ORDERS.localized(messages()).toProblem(new OrderError.Closed(7));
    assertEquals("O pedido {0} está fechado.", problem.getDetail());
  }

  @Test
  void leavesTheProblemOfTheMapperUntouched() {
    var shared = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The order is closed.");
    shared.setType(URI.create("https://example.com/problems/closed"));
    shared.setInstance(URI.create("/orders/7"));
    shared.setProperty("order", 7);
    LocaleContextHolder.setLocale(PORTUGUESE);
    ProblemMapper<OrderError> constant = error -> shared;
    var problem = constant.localized(messages()).toProblem(new OrderError.Closed(7));
    assertNotSame(shared, problem);
    assertEquals("The order is closed.", shared.getDetail());
    assertNull(shared.getProperties().get("missing"));
    assertEquals(URI.create("https://example.com/problems/closed"), problem.getType());
    assertEquals(URI.create("/orders/7"), problem.getInstance());
    assertEquals(Map.of("order", 7), problem.getProperties());
    assertEquals("Pedido fechado", problem.getTitle());
  }

  @Test
  void keepsTheTitleOfTheMapperWithoutAMessage() {
    var titled = ProblemDetail.forStatus(HttpStatus.CONFLICT);
    titled.setTitle("Order closed");
    LocaleContextHolder.setLocale(Locale.GERMAN);
    ProblemMapper<OrderError> constant = error -> titled;
    assertEquals(
        "Order closed",
        constant.localized(messages()).toProblem(new OrderError.Closed(7)).getTitle());
  }

  @Test
  void aMapperMustGiveAProblem() {
    ProblemMapper<OrderError> none = error -> null;
    var thrown =
        assertThrows(
            NullPointerException.class,
            () -> none.localized(messages()).toProblem(new OrderError.Late()));
    assertEquals("problem", thrown.getMessage());
  }

  @Test
  void rejectsMissingArguments() {
    assertThrows(NullPointerException.class, () -> ORDERS.localized(null));
    assertThrows(NullPointerException.class, () -> ORDERS.localized(messages(), null));
  }

  @RestController
  static final class Orders {
    @GetMapping("/orders/{id}")
    Result<String, OrderError> find(@PathVariable("id") int id) {
      return Result.err(new OrderError.Closed(id));
    }
  }

  @Test
  void springMvcAnswersInTheLanguageOfTheClient() throws Exception {
    ProblemMapper<Object> orders = error -> ORDERS.toProblem((OrderError) error);
    var mvc =
        MockMvcBuilders.standaloneSetup(new Orders())
            .setControllerAdvice(
                new ResultResponseAdvice(
                    orders.localized(
                        messages(), error -> new Object[] {((OrderError.Closed) error).id()})))
            .build();
    var answer =
        mvc.perform(get("/orders/7").header(HttpHeaders.ACCEPT_LANGUAGE, "pt-BR"))
            .andExpect(status().isConflict())
            .andReturn()
            .getResponse();
    answer.setCharacterEncoding("UTF-8");
    var body = answer.getContentAsString();
    assertEquals(true, body.contains("\"title\":\"Pedido fechado\""), body);
    assertEquals(true, body.contains("\"detail\":\"O pedido 7 está fechado.\""), body);
  }
}
