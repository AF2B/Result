package io.github.af2b.result.vavr.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import io.github.af2b.result.vavr.VavrResults;
import io.vavr.collection.Seq;
import io.vavr.control.Either;
import io.vavr.control.Validation;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class VavrSnippetsTest {

  record Order(int id) {}

  record Member(String id, String plan) {}

  // Checks still written with Vavr.
  private static Validation<String, String> memberId(String id) {
    return id.isBlank() ? Validation.invalid("id is required") : Validation.valid(id);
  }

  private static Validation<String, String> plan(String plan) {
    return plan.equals("BASIC") ? Validation.valid(plan) : Validation.invalid("no plan " + plan);
  }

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

  @Test
  void keepsEveryErrorOfACombinedValidation() {
    // @start region="combined"
    Validation<Seq<String>, Member> checked =
        Validation.combine(memberId(" "), plan("GOLD")).ap(Member::new);
    Result<Member, NonEmptyList<String>> member = VavrResults.fromCombined(checked);
    // @end
    assertEquals(Result.err(NonEmptyList.of("id is required", "no plan GOLD")), member);
  }
}
