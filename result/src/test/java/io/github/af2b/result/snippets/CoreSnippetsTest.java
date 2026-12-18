package io.github.af2b.result.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import io.github.af2b.result.Result;
import io.github.af2b.result.ResultStages;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end". They use the
// public API only, as the code of a user would.
class CoreSnippetsTest {

  sealed interface AgeError {
    record NotANumber(String text) implements AgeError {}
  }

  sealed interface MemberError {
    record NotFound(String id) implements MemberError {}

    record Suspended(String id) implements MemberError {}
  }

  record Member(String id) {
    static Member guest() {
      return new Member("GUEST");
    }
  }

  record Problem(String text) {
    Problem and(Problem other) {
      return new Problem(text + "; " + other.text());
    }
  }

  record Order(String customer, int items) {}

  private static Result<Integer, String> parse(String text) {
    return Result.attempt(NumberFormatException.class, () -> Integer.parseInt(text))
        .mapError(thrown -> "not a number: " + text);
  }

  @Test
  void switchCoversBothCases() {
    Result<Integer, String> result = parse("42");
    // @start region="switch"
    String message =
        switch (result) {
          case Result.Ok<Integer, String>(var value) -> "got " + value;
          case Result.Err<Integer, String>(var error) -> "failed: " + error;
        };
    // @end
    assertEquals("got 42", message);
  }

  @Test
  void mapErrorToWidensTheError() {
    String text = "x";
    Result<Integer, NumberFormatException> result =
        Result.attempt(NumberFormatException.class, () -> Integer.parseInt(text));
    // @start region="mapErrorTo"
    Result<Integer, AgeError> age =
        result.mapErrorTo(AgeError.class, thrown -> new AgeError.NotANumber(text));
    // @end
    assertEquals(Result.err(new AgeError.NotANumber(text)), age);
  }

  @Test
  void recoverCaseKeepsTheOtherCases() {
    Result<Member, MemberError> missing = Result.err(new MemberError.NotFound("M-404"));
    Result<Member, MemberError> suspended = Result.err(new MemberError.Suspended("M-001"));
    // @start region="recoverCase"
    Result<Member, MemberError> member =
        missing.recover(MemberError.NotFound.class, notFound -> Member.guest());
    // @end
    assertEquals(Result.ok(Member.guest()), member);
    assertEquals(
        suspended, suspended.recover(MemberError.NotFound.class, notFound -> Member.guest()));
  }

  @Test
  void streamDropsTheFailures() {
    List<String> lines = List.of("1", "x", "3");
    // @start region="stream"
    List<Integer> parsed =
        lines.stream().map(CoreSnippetsTest::parse).flatMap(Result::stream).toList();
    // @end
    assertEquals(List.of(1, 3), parsed);
  }

  @Test
  void reduceMergesTheErrors() {
    Result<String, Problem> customer = Result.err(new Problem("no customer"));
    Result<Integer, Problem> items = Result.err(new Problem("no items"));
    // @start region="reduce"
    Result<Order, Problem> order =
        Result.zipAll(customer, items, Order::new).mapError(errors -> errors.reduce(Problem::and));
    // @end
    assertEquals(Result.err(new Problem("no customer; no items")), order);
    assertEquals(new Problem("x"), NonEmptyList.of(new Problem("x")).reduce(Problem::and));
  }

  private static CompletionStage<Result<Integer, String>> fetchAge(String person) {
    return CompletableFuture.completedStage(parse(person.equals("ana") ? "42" : "x"));
  }

  private static CompletionStage<Result<String, String>> fetchBadge(int age) {
    return CompletableFuture.completedStage(Result.ok(age >= 18 ? "adult" : "minor"));
  }

  @Test
  void stagesChainWithoutNesting() throws Exception {
    // @start region="stages"
    CompletionStage<Result<String, String>> badge =
        ResultStages.compose(fetchAge("ana"), age -> fetchBadge(age));
    // @end
    assertEquals(Result.ok("adult"), badge.toCompletableFuture().get());
  }

  @Test
  void nonEmptySet() {
    // @start region="nonEmptySet"
    Optional<NonEmptySet<String>> codes = NonEmptySet.from(List.of("INC", "EXC", "INC"));
    // Optional[NonEmptySet[INC, EXC]]: duplicates are kept once, in order.
    // @end
    assertEquals(List.of("INC", "EXC"), List.copyOf(codes.orElseThrow().toSet()));
  }

  @Test
  void nonEmptyMap() {
    // @start region="nonEmptyMap"
    Optional<NonEmptyMap<String, Integer>> prices = NonEmptyMap.from(Map.of("basic", 300));
    Optional<Integer> basic = prices.orElseThrow().get("basic"); // Optional[300]
    // @end
    assertEquals(Optional.of(300), basic);
  }

  record NotFound(int id) {}

  @Test
  void context() {
    // @start region="context"
    Result<String, ErrorContext<NotFound>> order =
        Result.<String, NotFound>err(new NotFound(42))
            .context("loading order 42")
            .mapError(error -> error.within("handling request"));
    // describe(): "handling request: loading order 42: NotFound[id=42]"
    // @end
    assertEquals(
        "handling request: loading order 42: NotFound[id=42]",
        order.errorOptional().orElseThrow().describe());
  }

  @Test
  void rootOf() {
    Result<String, ErrorContext<ErrorContext<NotFound>>> order =
        Result.<String, NotFound>err(new NotFound(42))
            .context("loading order 42")
            .context("handling request");
    // @start region="rootOf"
    var detail =
        switch (ErrorContext.rootOf(order.errorOptional().orElseThrow())) {
          case NotFound missing -> "No order " + missing.id();
          default -> "Something went wrong";
        };
    // @end
    assertEquals("No order 42", detail);
  }

  @Test
  void failFast() throws Exception {
    // @start region="failFast"
    CompletionStage<Result<List<Integer>, String>> ages =
        ResultStages.traverseFailFast(List.of("ana", "bob"), person -> fetchAge(person));
    // The first error to complete answers; the other fetches are cancelled.
    // @end
    assertEquals(Result.err("not a number: x"), ages.toCompletableFuture().get());
  }
}
