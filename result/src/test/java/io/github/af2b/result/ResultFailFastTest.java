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
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;

class ResultFailFastTest {

  private static Result<List<Integer>, String> now(
      CompletionStage<Result<List<Integer>, String>> stage) throws Exception {
    return stage.toCompletableFuture().get();
  }

  @Test
  void keepsTheOrderOfTheStages() throws Exception {
    var first = new CompletableFuture<Result<Integer, String>>();
    var second = new CompletableFuture<Result<Integer, String>>();
    CompletionStage<Result<List<Integer>, String>> all =
        ResultStages.sequenceFailFast(List.of(first, second));
    second.complete(Result.ok(2));
    assertFalse(all.toCompletableFuture().isDone());
    first.complete(Result.ok(1));
    assertEquals(Result.ok(List.of(1, 2)), now(all));
  }

  @Test
  void stopsAtTheFirstErrorAndCancelsTheRest() throws Exception {
    var slow = new CompletableFuture<Result<Integer, String>>();
    var failing = new CompletableFuture<Result<Integer, String>>();
    CompletionStage<Result<List<Integer>, String>> all =
        ResultStages.sequenceFailFast(List.of(slow, failing));
    failing.complete(Result.err("refused"));
    assertEquals(Result.err("refused"), now(all));
    assertTrue(slow.isCancelled());
  }

  @Test
  void succeedsWithNothing() throws Exception {
    assertEquals(Result.ok(List.of()), now(ResultStages.sequenceFailFast(List.of())));
  }

  @Test
  void failsWithTheFirstFailureAndCancelsTheRest() {
    var slow = new CompletableFuture<Result<Integer, String>>();
    var broken = new CompletableFuture<Result<Integer, String>>();
    CompletionStage<Result<List<Integer>, String>> all =
        ResultStages.sequenceFailFast(List.of(slow, broken));
    broken.completeExceptionally(new IllegalStateException("down"));
    var thrown = assertThrows(ExecutionException.class, () -> now(all));
    assertInstanceOf(IllegalStateException.class, thrown.getCause());
    assertTrue(slow.isCancelled());
  }

  @Test
  void failsOnANullResult() {
    var slow = new CompletableFuture<Result<Integer, String>>();
    CompletionStage<Result<List<Integer>, String>> all =
        ResultStages.sequenceFailFast(
            List.of(slow, CompletableFuture.<Result<Integer, String>>completedFuture(null)));
    var thrown = assertThrows(ExecutionException.class, () -> now(all));
    assertInstanceOf(NullPointerException.class, thrown.getCause());
    assertTrue(slow.isCancelled());
  }

  @Test
  void cancellingTheAnswerCancelsTheStagesLeft() {
    var done = CompletableFuture.completedFuture(Result.<Integer, String>ok(1));
    var slow = new CompletableFuture<Result<Integer, String>>();
    CompletionStage<Result<List<Integer>, String>> all =
        ResultStages.sequenceFailFast(List.of(done, slow));
    assertTrue(all.toCompletableFuture().cancel(true));
    assertTrue(slow.isCancelled());
    assertFalse(done.isCancelled());
  }

  @Test
  void aTimeoutOfTheAnswerCancelsTheStagesLeft() {
    var slow = new CompletableFuture<Result<Integer, String>>();
    var all = ResultStages.sequenceFailFast(List.of(slow)).toCompletableFuture();
    all.completeExceptionally(new TimeoutException());
    assertTrue(slow.isCancelled());
  }

  @Test
  void traversesItems() throws Exception {
    var started = new ArrayList<String>();
    CompletionStage<Result<List<Integer>, String>> lengths =
        ResultStages.traverseFailFast(
            List.of("a", "bb"),
            text -> {
              started.add(text);
              return CompletableFuture.completedStage(Result.ok(text.length()));
            });
    assertEquals(Result.ok(List.of(1, 2)), now(lengths));
    assertEquals(List.of("a", "bb"), started);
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
                ResultStages.traverseFailFast(
                    List.of("1", "2", "3"),
                    text ->
                        switch (text) {
                          case "1" -> opaque;
                          case "2" -> started;
                          default -> throw new IllegalStateException("refused");
                        }));
    assertEquals(List.of(unsupported), List.of(refused.getSuppressed()));
    assertTrue(started.isCancelled());
  }

  @Test
  void cancelsTheStartedStepsWhenAStepFails() {
    var started = new CompletableFuture<Result<Integer, String>>();
    assertThrows(
        IllegalStateException.class,
        () ->
            ResultStages.<String, Integer, String>traverseFailFast(
                List.of("a", "b"),
                text -> {
                  if (text.equals("b")) {
                    throw new IllegalStateException("broken step");
                  }
                  return started;
                }));
    assertTrue(started.isCancelled());
    var first = new CompletableFuture<Result<Integer, String>>();
    assertThrows(
        NullPointerException.class,
        () ->
            ResultStages.<String, Integer, String>traverseFailFast(
                List.of("a", "b"), text -> text.equals("a") ? first : null));
    assertTrue(first.isCancelled());
  }

  @Test
  void takesAnyIterable() throws Exception {
    var stages =
        new java.util.LinkedHashSet<CompletionStage<Result<Integer, String>>>(
            List.of(CompletableFuture.completedStage(Result.ok(1))));
    assertEquals(Result.ok(List.of(1)), now(ResultStages.sequenceFailFast(stages)));
  }

  @Test
  void rejectsNull() {
    var stages = new ArrayList<CompletionStage<Result<Integer, String>>>();
    stages.add(null);
    assertThrows(NullPointerException.class, () -> ResultStages.sequenceFailFast(null));
    assertThrows(NullPointerException.class, () -> ResultStages.sequenceFailFast(stages));
    assertThrows(
        NullPointerException.class,
        () ->
            ResultStages.<String, Integer, String>traverseFailFast(
                null, text -> CompletableFuture.completedStage(Result.ok(1))));
    assertThrows(
        NullPointerException.class,
        () -> ResultStages.<String, Integer, String>traverseFailFast(List.of("a"), null));
  }
}
