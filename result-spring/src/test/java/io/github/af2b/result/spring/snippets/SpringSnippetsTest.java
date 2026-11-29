package io.github.af2b.result.spring.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.spring.ProblemMapper;
import io.github.af2b.result.spring.ResultResponseAdvice;
import io.github.af2b.result.spring.ResultResponses;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class SpringSnippetsTest {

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
            case OrderError.NotFound notFound -> ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
            case OrderError.Closed closed ->
                ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The order is closed.");
          };
  // @end

  private final OrderService orders = new OrderService();

  // @start region="entity"
  @PostMapping("/orders")
  ResponseEntity<?> create(@RequestBody OrderRequest request) {
    return ResultResponses.toResponse(orders.create(request), HttpStatus.CREATED, mapper);
  }

  // @end

  // @start region="advice"
  @Bean
  ResultResponseAdvice resultResponseAdvice() {
    return new ResultResponseAdvice(error ->
        switch (error) {
          case OrderError.NotFound notFound -> ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
          default -> ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        });
  }

  // @end

  @Test
  void theExamplesAnswerAsDocumented() {
    assertEquals(HttpStatus.CREATED, create(new OrderRequest("book")).getStatusCode());
    assertEquals(
        HttpStatus.CONFLICT.value(), mapper.toProblem(new OrderError.Closed()).getStatus());
    assertEquals(resultResponseAdvice().getClass(), ResultResponseAdvice.class);
  }
}
