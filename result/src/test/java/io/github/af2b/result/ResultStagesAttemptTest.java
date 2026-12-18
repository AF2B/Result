package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import org.junit.jupiter.api.Test;

class ResultStagesAttemptTest {

  private final IOException disk = new IOException("disk");

  private static Throwable failureOf(CompletionStage<?> stage) {
    return assertThrows(CompletionException.class, stage.toCompletableFuture()::join).getCause();
  }

  // A stage that a later step fails: its dependents see the exception wrapped.
  private static <T> CompletionStage<T> wrapped(Throwable failure) {
    return CompletableFuture.<T>failedFuture(failure).thenApply(value -> value);
  }

  @Test
  void aValueIsASuccess() {
    var stage = ResultStages.attempt(IOException.class, CompletableFuture.completedStage("INV-1"));
    assertEquals(Result.ok("INV-1"), stage.toCompletableFuture().join());
  }

  @Test
  void theExpectedExceptionIsAnError() {
    var direct = ResultStages.attempt(IOException.class, CompletableFuture.failedStage(disk));
    assertEquals(Result.err(disk), direct.toCompletableFuture().join());
    var later = ResultStages.<String, IOException>attempt(IOException.class, wrapped(disk));
    assertEquals(Result.err(disk), later.toCompletableFuture().join());
  }

  @Test
  void aSubclassOfTheExpectedExceptionIsAnError() {
    var missing = new FileNotFoundException("pre-invoice.csv");
    var stage = ResultStages.<String, IOException>attempt(IOException.class, wrapped(missing));
    assertEquals(Result.err(missing), stage.toCompletableFuture().join());
  }

  @Test
  void anyOtherFailureKeepsFailingTheStage() {
    var bug = new IllegalStateException("bug");
    assertSame(
        bug,
        failureOf(
            ResultStages.<String, IOException>attempt(
                IOException.class, CompletableFuture.failedStage(bug))));
    assertSame(
        bug, failureOf(ResultStages.<String, IOException>attempt(IOException.class, wrapped(bug))));
  }

  @Test
  void aCompletionWithoutACauseKeepsFailingTheStage() {
    var empty = new CompletionException(null);
    var stage =
        ResultStages.<String, IOException>attempt(
            IOException.class, CompletableFuture.failedStage(empty));
    assertSame(empty, assertThrows(CompletionException.class, stage.toCompletableFuture()::join));
  }

  @Test
  void aNullValueFailsTheStage() {
    var stage =
        ResultStages.<String, IOException>attempt(
            IOException.class, CompletableFuture.completedStage(null));
    var missing = assertInstanceOf(NullPointerException.class, failureOf(stage));
    assertEquals("value", missing.getMessage());
  }

  @Test
  void theStageWaitsForTheGivenOne() {
    var pending = new CompletableFuture<String>();
    var stage = ResultStages.attempt(IOException.class, pending).toCompletableFuture();
    assertEquals(false, stage.isDone());
    pending.completeExceptionally(disk);
    assertEquals(Result.err(disk), stage.join());
  }

  @Test
  void rejectsMissingArguments() {
    var stage = CompletableFuture.completedStage("INV-1");
    assertThrows(NullPointerException.class, () -> ResultStages.attempt(null, stage));
    assertThrows(NullPointerException.class, () -> ResultStages.attempt(IOException.class, null));
  }
}
