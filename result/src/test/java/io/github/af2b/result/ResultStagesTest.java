package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.errorprone.annotations.CanIgnoreReturnValue;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Test;

class ResultStagesTest {

  private static final int VALUE = 7;
  private static final String ERROR = "broken";

  // Like fail(), it stands in for a value of any type.
  @SuppressWarnings("TypeParameterUnusedInFormals")
  @CanIgnoreReturnValue
  private static <T> T never() {
    return fail("the function must not be called");
  }

  private static CompletionStage<Result<Integer, String>> success() {
    return CompletableFuture.completedStage(Result.ok(VALUE));
  }

  private static CompletionStage<Result<Integer, String>> failure() {
    return CompletableFuture.completedStage(Result.err(ERROR));
  }

  private static <T> T settled(CompletionStage<T> stage)
      throws ExecutionException, InterruptedException {
    return stage.toCompletableFuture().get();
  }

  private static void assertFailsWith(Class<? extends Throwable> cause, CompletionStage<?> stage) {
    var thrown = assertThrows(ExecutionException.class, () -> settled(stage));
    assertInstanceOf(cause, thrown.getCause());
  }

  @Test
  void mapTransformsTheValue() throws Exception {
    assertEquals(Result.ok(VALUE * 2), settled(ResultStages.map(success(), value -> value * 2)));
    assertEquals(Result.err(ERROR), settled(ResultStages.map(failure(), value -> never())));
  }

  @Test
  void mapErrorTransformsTheError() throws Exception {
    assertEquals(
        Result.err(ERROR.length()), settled(ResultStages.mapError(failure(), String::length)));
    assertEquals(Result.ok(VALUE), settled(ResultStages.mapError(success(), error -> never())));
  }

  @Test
  void flatMapChainsAStepThatAnswersAtOnce() throws Exception {
    assertEquals(
        Result.ok("7"), settled(ResultStages.flatMap(success(), value -> Result.ok("" + value))));
    assertEquals(
        Result.err("rejected"),
        settled(ResultStages.flatMap(success(), value -> Result.<String, String>err("rejected"))));
    assertEquals(Result.err(ERROR), settled(ResultStages.flatMap(failure(), value -> never())));
  }

  @Test
  void composeWaitsForTheNextStep() throws Exception {
    var next = new CompletableFuture<Result<String, String>>();
    var chained = ResultStages.compose(success(), value -> next);
    assertFalse(chained.toCompletableFuture().isDone());

    next.complete(Result.ok("done"));

    assertEquals(Result.ok("done"), settled(chained));
    assertEquals(Result.err(ERROR), settled(ResultStages.compose(failure(), value -> never())));
  }

  @Test
  void recoverReplacesTheError() throws Exception {
    assertEquals(
        Result.ok(ERROR.length()), settled(ResultStages.recover(failure(), String::length)));
    assertEquals(Result.ok(VALUE), settled(ResultStages.recover(success(), error -> never())));
  }

  @Test
  void recoverReplacesOnlyOneCaseOfTheError() throws Exception {
    CompletionStage<Result<Integer, Exception>> missing =
        CompletableFuture.completedStage(Result.err(new FileNotFoundException(ERROR)));
    CompletionStage<Result<Integer, Exception>> broken =
        CompletableFuture.completedStage(Result.err(new IOException(ERROR)));
    assertEquals(
        Result.ok(ERROR.length()),
        settled(
            ResultStages.recover(
                missing, FileNotFoundException.class, error -> error.getMessage().length())));
    var stillBroken =
        settled(ResultStages.recover(broken, FileNotFoundException.class, error -> never()));
    assertEquals(IOException.class, stillBroken.errorOptional().orElseThrow().getClass());
    assertEquals(
        Result.ok(VALUE), settled(ResultStages.recover(success(), String.class, error -> never())));
    assertThrows(
        NullPointerException.class,
        () -> ResultStages.recover(failure(), (Class<String>) null, error -> 0));
    assertThrows(
        NullPointerException.class, () -> ResultStages.recover(failure(), String.class, null));
  }

  @Test
  void contextRecordsTheStepOfTheError() throws Exception {
    assertEquals(
        Result.err(ErrorContext.of(ERROR, "loading order 42")),
        settled(ResultStages.context(failure(), "loading order 42")));
    assertEquals(Result.ok(VALUE), settled(ResultStages.context(success(), "loading order 42")));
  }

  @Test
  void orElseTriesTheAlternative() throws Exception {
    assertEquals(
        Result.err(ERROR.length()),
        settled(ResultStages.orElse(failure(), error -> Result.err(error.length()))));
    assertEquals(
        Result.ok(VALUE), settled(ResultStages.orElse(failure(), error -> Result.ok(VALUE))));
    assertEquals(Result.ok(VALUE), settled(ResultStages.orElse(success(), error -> never())));
  }

  @Test
  void orElseComposeTriesTheAlternative() throws Exception {
    var alternative = new CompletableFuture<Result<Integer, Integer>>();
    var chained = ResultStages.orElseCompose(failure(), error -> alternative);
    assertFalse(chained.toCompletableFuture().isDone());

    alternative.complete(Result.err(404));

    assertEquals(Result.err(404), settled(chained));
    assertEquals(
        Result.ok(VALUE), settled(ResultStages.orElseCompose(success(), error -> never())));
  }

  @Test
  void aFailedStageFailsTheChain() {
    CompletionStage<Result<Integer, String>> broken =
        CompletableFuture.failedStage(new IllegalStateException());
    assertFailsWith(IllegalStateException.class, ResultStages.map(broken, value -> value));
    assertFailsWith(IllegalStateException.class, ResultStages.compose(success(), value -> broken));
  }

  @Test
  void aNullResultFailsTheChain() {
    CompletionStage<Result<Integer, String>> empty = CompletableFuture.completedStage(null);
    assertFailsWith(NullPointerException.class, ResultStages.map(empty, value -> value));
    assertFailsWith(NullPointerException.class, ResultStages.mapError(empty, error -> error));
    assertFailsWith(NullPointerException.class, ResultStages.flatMap(empty, Result::ok));
    assertFailsWith(NullPointerException.class, ResultStages.compose(empty, value -> success()));
    assertFailsWith(NullPointerException.class, ResultStages.recover(empty, error -> 0));
    assertFailsWith(NullPointerException.class, ResultStages.context(empty, "loading"));
    assertFailsWith(
        NullPointerException.class, ResultStages.orElse(empty, error -> Result.ok(VALUE)));
    assertFailsWith(
        NullPointerException.class, ResultStages.orElseCompose(empty, error -> success()));
    assertFailsWith(NullPointerException.class, ResultStages.compose(success(), value -> empty));
    assertFailsWith(
        NullPointerException.class, ResultStages.orElseCompose(failure(), error -> empty));
  }

  @Test
  void aStepThatGivesNoStageFailsTheChain() {
    assertFailsWith(NullPointerException.class, ResultStages.compose(success(), value -> null));
    assertFailsWith(
        NullPointerException.class, ResultStages.orElseCompose(failure(), error -> null));
  }

  @Test
  void argumentsMustBeGiven() {
    assertThrows(NullPointerException.class, () -> ResultStages.map(null, value -> value));
    assertThrows(NullPointerException.class, () -> ResultStages.map(success(), null));
    assertThrows(NullPointerException.class, () -> ResultStages.mapError(success(), null));
    assertThrows(NullPointerException.class, () -> ResultStages.flatMap(success(), null));
    assertThrows(NullPointerException.class, () -> ResultStages.compose(success(), null));
    assertThrows(NullPointerException.class, () -> ResultStages.recover(success(), null));
    assertThrows(NullPointerException.class, () -> ResultStages.context(success(), null));
    assertThrows(NullPointerException.class, () -> ResultStages.orElse(success(), null));
    assertThrows(NullPointerException.class, () -> ResultStages.orElseCompose(success(), null));
  }
}
