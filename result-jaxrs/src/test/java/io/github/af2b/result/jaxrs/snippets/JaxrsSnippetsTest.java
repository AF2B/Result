package io.github.af2b.result.jaxrs.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.jaxrs.ErrorMapper;
import io.github.af2b.result.jaxrs.Problem;
import io.github.af2b.result.jaxrs.ResultResponseFilter;
import jakarta.ws.rs.core.Application;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.util.Set;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class JaxrsSnippetsTest {

  sealed interface OrderError {
    record NotFound() implements OrderError {}

    record Closed() implements OrderError {}
  }

  // @start region="mapper"
  ErrorMapper<OrderError> mapper =
      error ->
          switch (error) {
            case OrderError.NotFound() -> Problem.response(Response.Status.NOT_FOUND, null);
            case OrderError.Closed() ->
                Problem.response(Response.Status.CONFLICT, "The order is closed.");
          };

  // @end

  // @start region="filter"
  @Provider
  public static class OrderResults extends ResultResponseFilter {
    public OrderResults() {
      super(error ->
          switch (error) {
            case OrderError.NotFound() -> Problem.response(Response.Status.NOT_FOUND, null);
            default -> ErrorMapper.webApplicationExceptions().toResponse(error);
          });
    }
  }

  public static class Shop extends Application {
    @Override
    public Set<Class<?>> getClasses() {
      return Set.of(OrderResults.class);
    }
  }

  // @end

  @Test
  void theExamplesAnswerAsDocumented() {
    assertEquals(409, mapper.toResponse(new OrderError.Closed()).getStatus());
    assertEquals(Set.of(OrderResults.class), new Shop().getClasses());
    assertEquals(ResultResponseFilter.class, OrderResults.class.getSuperclass());
  }
}
