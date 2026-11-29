package io.github.af2b.result.vavr.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.vavr.VavrResults;
import io.vavr.control.Either;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class VavrSnippetsTest {

  record Order(int id) {}

  // Code still written with Vavr.
  private static Either<String, Order> findOrder(int id) {
    return Either.right(new Order(id));
  }

  @Test
  void convertsBothWays() {
    int id = 7;
    // @start region="convert"
    Result<Order, String> order = VavrResults.fromEither(findOrder(id));
    Either<String, Order> back = VavrResults.toEither(order);
    // @end
    assertEquals(Result.ok(new Order(id)), order);
    assertEquals(findOrder(id), back);
  }
}
