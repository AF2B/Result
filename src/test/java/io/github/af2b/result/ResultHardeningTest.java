package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.errorprone.annotations.CanIgnoreReturnValue;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Test;

class ResultHardeningTest {

  private static final int FIRST = 1;
  private static final int SECOND = 2;
  private static final int THIRD = 3;
  private static final int FOURTH = 4;
  private static final int FIFTH = 5;
  private static final String FAILURE = "failure";
  private static final String OTHER = "other";

  private static final Result<Integer, String> SUCCESS = Result.ok(FIRST);
  private static final Result<Integer, String> FAILED = Result.err(FAILURE);

  // Like fail(), it stands in for a value of any type.
  @SuppressWarnings("TypeParameterUnusedInFormals")
  @CanIgnoreReturnValue
  private static <T> T never() {
    return fail("the function must not be called");
  }

  private static Result<Integer, String> ok(int value) {
    return Result.ok(value);
  }

  private static Result<Integer, String> err(String error) {
    return Result.err(error);
  }

  @Test
  void reusesTheCaseThatPassesThrough() {
    assertSame(FAILED, FAILED.map(value -> never()));
    assertSame(FAILED, FAILED.flatMap(value -> never()));
    assertSame(SUCCESS, SUCCESS.mapError(error -> never()));
    assertSame(SUCCESS, SUCCESS.mapErrorTo(CharSequence.class, error -> never()));
    assertSame(SUCCESS, SUCCESS.orElse(error -> never()));
  }

  @Test
  void throwsTheExceptionBuiltFromTheError() throws IOException {
    var thrown = assertThrows(IOException.class, () -> FAILED.orElseThrow(IOException::new));

    assertEquals(FAILURE, thrown.getMessage());
    assertEquals(FIRST, SUCCESS.<IOException>orElseThrow(error -> never()));
    assertThrows(NullPointerException.class, () -> FAILED.orElseThrow(error -> null));
  }

  @Test
  void zipsThreeToFiveResults() {
    assertEquals(
        Result.ok(FIRST + SECOND + THIRD),
        Result.zipAll(ok(FIRST), ok(SECOND), ok(THIRD), (a, b, c) -> a + b + c));
    assertEquals(
        Result.ok(FIRST + SECOND + THIRD + FOURTH),
        Result.zipAll(ok(FIRST), ok(SECOND), ok(THIRD), ok(FOURTH), (a, b, c, d) -> a + b + c + d));
    assertEquals(
        Result.ok(FIRST + SECOND + THIRD + FOURTH + FIFTH),
        Result.zipAll(
            ok(FIRST),
            ok(SECOND),
            ok(THIRD),
            ok(FOURTH),
            ok(FIFTH),
            (a, b, c, d, e) -> a + b + c + d + e));
  }

  @Test
  void zipKeepsEveryErrorInArgumentOrder() {
    var errors = List.of("1", "2", "3", "4", "5");

    Result<Integer, NonEmptyList<String>> outcome =
        Result.zipAll(
            err(errors.get(0)),
            ok(SECOND),
            err(errors.get(2)),
            err(errors.get(3)),
            err(errors.get(4)),
            (a, b, c, d, e) -> never());

    assertEquals(
        List.of(errors.get(0), errors.get(2), errors.get(3), errors.get(4)),
        outcome.fold(value -> never(), NonEmptyList::toList));
  }

  @Test
  void transformsCountsAndJoinsNonEmptyLists() {
    var numbers = new NonEmptyList<>(FIRST, List.of(SECOND, THIRD));
    var visited = new ArrayList<Integer>();
    numbers.forEach(visited::add);

    assertEquals(THIRD, numbers.size());
    assertEquals(new NonEmptyList<>("1", List.of("2", "3")), numbers.map(String::valueOf));
    assertEquals(
        List.of(FIRST, SECOND, THIRD, FOURTH), numbers.concat(NonEmptyList.of(FOURTH)).toList());
    assertEquals(List.of(FIRST, SECOND, THIRD), visited);
    assertThrows(UnsupportedOperationException.class, () -> numbers.iterator().remove());
  }

  @Test
  void settlesAStageWithAValue() {
    var stage = Result.fromStage(IOException.class, CompletableFuture.completedFuture(FIRST));

    assertEquals(Result.ok(FIRST), stage.toCompletableFuture().join());
  }

  @Test
  void settlesTheExpectedFailureEvenWhenWrapped() {
    var missing = new IOException(FAILURE);
    CompletableFuture<Integer> wrapped =
        CompletableFuture.failedFuture(new CompletionException(missing));

    var stage = Result.fromStage(IOException.class, wrapped);

    assertEquals(Result.err(missing), stage.toCompletableFuture().join());
  }

  @Test
  void unwrapsAnExecutionException() {
    var missing = new IOException(FAILURE);
    CompletableFuture<Integer> wrapped =
        CompletableFuture.failedFuture(new ExecutionException(missing));

    var stage = Result.fromStage(IOException.class, wrapped);

    assertEquals(Result.err(missing), stage.toCompletableFuture().join());
  }

  @Test
  void keepsAnUnexpectedFailure() {
    var unexpected = new IllegalStateException(OTHER);
    CompletableFuture<Integer> failed = CompletableFuture.failedFuture(unexpected);

    var stage = Result.fromStage(IOException.class, failed).toCompletableFuture();

    var thrown = assertThrows(ExecutionException.class, stage::get);
    assertSame(unexpected, thrown.getCause());
  }

  @Test
  void failsOnANullValue() {
    CompletableFuture<Integer> empty = CompletableFuture.completedFuture(null);

    var stage = Result.fromStage(Exception.class, empty).toCompletableFuture();

    var thrown = assertThrows(ExecutionException.class, stage::get);
    assertInstanceOf(NullPointerException.class, thrown.getCause());
  }
}
