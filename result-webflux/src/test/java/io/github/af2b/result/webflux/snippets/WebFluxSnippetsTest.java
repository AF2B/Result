package io.github.af2b.result.webflux.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.webflux.ProblemMapper;
import io.github.af2b.result.webflux.ResultResponseHandler;
import io.github.af2b.result.webflux.ResultResponses;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.reactive.accept.RequestedContentTypeResolver;
import org.springframework.web.reactive.accept.RequestedContentTypeResolverBuilder;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class WebFluxSnippetsTest {

  sealed interface OrderError {
    record NotFound() implements OrderError {}

    record Closed() implements OrderError {}
  }

  record OrderRequest(String item) {}

  record Order(String item) {}

  static final class OrderService {
    Result<Order, OrderError> create(OrderRequest request) {
      return Result.ok(new Order(request.item()));
    }
  }

  // @start region="mapper"
  ProblemMapper<OrderError> mapper =
      error ->
          switch (error) {
            case OrderError.NotFound() -> ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
            case OrderError.Closed() ->
                ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The order is closed.");
          };

  // @end

  // @start region="annotated"
  @ResponseStatus(code = HttpStatus.NOT_FOUND, reason = "No such order.")
  record MissingOrder(int id) {}

  ProblemMapper<Object> annotated = ProblemMapper.responseStatuses();

  // annotated.toProblem(new MissingOrder(7)) is a 404 problem with the detail "No such order."
  // @end

  // @start region="localized"
  // messages.properties, with messages_pt_BR.properties and the others beside it:
  //   problemDetail.title.com.example.OrderError$Closed=Closed order
  //   problemDetail.com.example.OrderError$Closed=The order is closed.
  // Give this mapper itself to the handler of results, which translates in the locale of each
  // request.
  @Bean
  ProblemMapper<Object> problemMapper(MessageSource messages) {
    return ProblemMapper.responseStatuses().localized(messages);
  }

  // @end

  private final OrderService orders = new OrderService();

  // @start region="entity"
  @PostMapping("/orders")
  ResponseEntity<?> create(@RequestBody OrderRequest request) {
    return ResultResponses.toResponse(orders.create(request), HttpStatus.CREATED, mapper);
  }

  // @end

  // @start region="handler"
  @Bean
  ResultResponseHandler resultResponseHandler(
      ServerCodecConfigurer serverCodecConfigurer,
      RequestedContentTypeResolver webFluxContentTypeResolver,
      ReactiveAdapterRegistry webFluxAdapterRegistry) {
    return new ResultResponseHandler(
        serverCodecConfigurer.getWriters(),
        webFluxContentTypeResolver,
        webFluxAdapterRegistry,
        ProblemMapper.responseStatuses());
  }

  // @end

  @Test
  void theExamplesAnswerAsDocumented() {
    assertEquals(HttpStatus.CREATED, create(new OrderRequest("book")).getStatusCode());
    assertEquals(
        HttpStatus.CONFLICT.value(), mapper.toProblem(new OrderError.Closed()).getStatus());
    var missing = annotated.toProblem(new MissingOrder(7));
    assertEquals("No such order.", missing.getDetail());
    var handler =
        resultResponseHandler(
            ServerCodecConfigurer.create(),
            new RequestedContentTypeResolverBuilder().build(),
            ReactiveAdapterRegistry.getSharedInstance());
    assertEquals(-1, handler.getOrder());
    var messages = new StaticMessageSource();
    messages.addMessage(
        "problemDetail." + MissingOrder.class.getName(), Locale.ENGLISH, "Order not found.");
    LocaleContextHolder.setLocale(Locale.ENGLISH);
    try {
      assertEquals(
          "Order not found.", problemMapper(messages).toProblem(new MissingOrder(7)).getDetail());
    } finally {
      LocaleContextHolder.resetLocaleContext();
    }
  }
}
