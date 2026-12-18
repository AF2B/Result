package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Test;

class ResultAsyncTest {

  private static final String FIRST_ERROR = "first";
  private static final String SECOND_ERROR = "second";

  private static CompletableFuture<Result<Integer, String>> done(Result<Integer, String> result) {
    return CompletableFuture.completedFuture(result);
  }

  private static <T> T settled(CompletionStage<T> stage)
      throws ExecutionException, InterruptedException {
    return stage.toCompletableFuture().get();
  }

  @Test
  void sequenceAsyncKeepsTheOrderOfTheStages() throws Exception {
    var slow = new CompletableFuture<Result<Integer, String>>();
    var fast = done(Result.ok(2));
    var combined = Result.<Integer, String>sequenceAsync(List.of(slow, fast));
    assertFalse(combined.toCompletableFuture().isDone());

    slow.complete(Result.ok(1));

    assertEquals(Result.ok(List.of(1, 2)), settled(combined));
  }

  @Test
  void sequenceAsyncGivesTheFirstErrorInStageOrder() throws Exception {
    var first = new CompletableFuture<Result<Integer, String>>();
    var second = done(Result.err(SECOND_ERROR));
    var combined = Result.<Integer, String>sequenceAsync(List.of(first, second));

    first.complete(Result.err(FIRST_ERROR));

    assertEquals(Result.err(FIRST_ERROR), settled(combined));
  }

  @Test
  void sequenceAsyncOfNothingIsAnEmptyList() throws Exception {
    assertEquals(Result.ok(List.of()), settled(Result.<Integer, String>sequenceAsync(List.of())));
  }

  @Test
  void sequenceAllAsyncKeepsEveryError() throws Exception {
    var stages =
        List.of(done(Result.err(FIRST_ERROR)), done(Result.ok(1)), done(Result.err(SECOND_ERROR)));
    assertEquals(
        Result.err(new NonEmptyList<>(FIRST_ERROR, List.of(SECOND_ERROR))),
        settled(Result.<Integer, String>sequenceAllAsync(stages)));
    assertEquals(
        Result.ok(List.of(1, 2)),
        settled(
            Result.<Integer, String>sequenceAllAsync(
                List.of(done(Result.ok(1)), done(Result.ok(2))))));
  }

  @Test
  void aFailedStageFailsTheWhole() {
    var broken =
        CompletableFuture.<Result<Integer, String>>failedFuture(new IllegalStateException());
    var thrown =
        assertThrows(
            ExecutionException.class,
            () ->
                settled(
                    Result.<Integer, String>sequenceAsync(List.of(done(Result.ok(1)), broken))));
    assertInstanceOf(IllegalStateException.class, thrown.getCause());
  }

  @Test
  void aNullResultFailsTheWhole() {
    var empty = CompletableFuture.<Result<Integer, String>>completedFuture(null);
    var thrown =
        assertThrows(
            ExecutionException.class,
            () -> settled(Result.<Integer, String>sequenceAsync(List.of(empty))));
    assertInstanceOf(NullPointerException.class, thrown.getCause());
  }

  @Test
  void traverseAsyncStartsEveryStepBeforeWaiting() throws Exception {
    var pending = new ArrayList<CompletableFuture<Result<Integer, String>>>();
    CompletionStage<Result<List<Integer>, String>> combined =
        Result.traverseAsync(
            List.of("1", "2"),
            text -> {
              var step = new CompletableFuture<Result<Integer, String>>();
              pending.add(step);
              return step;
            });
    assertEquals(2, pending.size());

    pending.get(1).complete(Result.ok(2));
    pending.get(0).complete(Result.ok(1));

    assertEquals(Result.ok(List.of(1, 2)), settled(combined));
  }

  @Test
  void traverseAllAsyncKeepsEveryErrorInTheOrderOfTheItems() throws Exception {
    var later = new CompletableFuture<Result<Integer, String>>();
    var combined =
        Result.<String, Integer, String>traverseAllAsync(
            List.of("a", "1", "b"),
            text ->
                text.equals("a")
                    ? later
                    : done(text.equals("1") ? Result.ok(1) : Result.err("not a number: " + text)));
    assertFalse(combined.toCompletableFuture().isDone());
    later.complete(Result.err("not a number: a"));
    assertEquals(
        Result.err(new NonEmptyList<>("not a number: a", List.of("not a number: b"))),
        settled(combined));
    assertEquals(
        Result.ok(List.of(1, 2)),
        settled(
            Result.<String, Integer, String>traverseAllAsync(
                List.of("1", "2"), text -> done(Result.ok(Integer.valueOf(text))))));
  }

  @Test
  void traverseAllAsyncCancelsTheStartedStepsWhenAStepFails() {
    var started = new CompletableFuture<Result<Integer, String>>();
    assertThrows(
        NullPointerException.class,
        () ->
            Result.<String, Integer, String>traverseAllAsync(
                List.of("1", "2"), text -> text.equals("1") ? started : null));
    assertTrue(started.isCancelled());
    assertThrows(
        NullPointerException.class,
        () -> Result.traverseAllAsync(null, text -> done(Result.ok(1))));
    assertThrows(NullPointerException.class, () -> Result.traverseAllAsync(List.of("1"), null));
  }

  @Test
  void aStageThatCannotBeCancelledDoesNotHideTheFailure() {
    var unsupported = new UnsupportedOperationException("not a future");
    var opaque =
        new CompletableFuture<Result<Integer, String>>() {
          @Override
          public CompletableFuture<Result<Integer, String>> toCompletableFuture() {
            throw unsupported;
          }
        };
    var started = new CompletableFuture<Result<Integer, String>>();
    var refused =
        assertThrows(
            IllegalStateException.class,
            () ->
                Result.traverseAsync(
                    List.of("1", "2", "3"),
                    text ->
                        switch (text) {
                          case "1" -> opaque;
                          case "2" -> started;
                          default -> throw new IllegalStateException("refused");
                        }));
    assertEquals("refused", refused.getMessage());
    assertEquals(List.of(unsupported), List.of(refused.getSuppressed()));
    assertTrue(started.isCancelled());
  }

  @Test
  void traverseAsyncCancelsTheStartedStepsWhenAStepFails() {
    var started = new CompletableFuture<Result<Integer, String>>();
    var refused =
        assertThrows(
            IllegalStateException.class,
            () ->
                Result.traverseAsync(
                    List.of("1", "2"),
                    text -> {
                      if (text.equals("2")) {
                        throw new IllegalStateException("refused");
                      }
                      return started;
                    }));
    assertEquals("refused", refused.getMessage());
    assertTrue(started.isCancelled());

    var startedBeforeNull = new CompletableFuture<Result<Integer, String>>();
    assertThrows(
        NullPointerException.class,
        () ->
            Result.traverseAsync(
                List.of("1", "2"), text -> text.equals("1") ? startedBeforeNull : null));
    assertTrue(startedBeforeNull.isCancelled());
  }

  @Test
  void stagesMustBeGiven() {
    assertThrows(NullPointerException.class, () -> Result.sequenceAsync(null));
    var withNull = new ArrayList<CompletionStage<Result<Integer, String>>>();
    withNull.add(null);
    assertThrows(NullPointerException.class, () -> Result.sequenceAllAsync(withNull));
    assertThrows(
        NullPointerException.class, () -> Result.traverseAsync(null, text -> done(Result.ok(1))));
    assertThrows(NullPointerException.class, () -> Result.traverseAsync(List.of("1"), null));
    assertThrows(
        NullPointerException.class, () -> Result.traverseAsync(List.of("1"), text -> null));
  }
}
