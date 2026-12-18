package io.github.af2b.result.grpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.af2b.result.Result;
import io.grpc.Status;
import io.grpc.StatusException;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class AttemptAsyncTest {

  private static <T> Result<T, Status> joined(CompletionStage<Result<T, Status>> stage) {
    return stage.toCompletableFuture().join();
  }

  private static Throwable failureOf(CompletionStage<?> stage) {
    return assertThrows(CompletionException.class, stage.toCompletableFuture()::join).getCause();
  }

  @Test
  void theAnswerIsTheValue() {
    CompletionStage<Result<String, Status>> plan =
        GrpcResults.attemptAsync(answer -> {
          answer.onNext("Basic");
          answer.onCompleted();
        });
    assertEquals(Result.ok("Basic"), joined(plan));
  }

  @Test
  void theStageWaitsForTheCallToComplete() {
    var observer = new AtomicReference<StreamObserver<String>>();
    var plan = GrpcResults.<String>attemptAsync(observer::set).toCompletableFuture();
    observer.get().onNext("Basic");
    assertFalse(plan.isDone());
    observer.get().onCompleted();
    assertEquals(Result.ok("Basic"), plan.join());
  }

  @Test
  void theStatusOfAFailedCallIsTheError() {
    var notFound = Status.NOT_FOUND.withDescription("plan gold");
    var runtime =
        GrpcResults.<String>attemptAsync(
            answer -> answer.onError(new StatusRuntimeException(notFound)));
    assertSame(notFound, joined(runtime).errorOptional().orElseThrow());
    var checked =
        GrpcResults.<String>attemptAsync(answer -> answer.onError(new StatusException(notFound)));
    assertSame(notFound, joined(checked).errorOptional().orElseThrow());
  }

  @Test
  void aCallThatFailsToStartIsAnError() {
    var plan =
        GrpcResults.<String>attemptAsync(answer -> {
          throw new StatusRuntimeException(Status.UNAVAILABLE);
        });
    assertEquals(Status.Code.UNAVAILABLE, joined(plan).errorOptional().orElseThrow().getCode());
  }

  @Test
  void anExceptionWithoutAStatusFailsTheStage() {
    var bug = new IllegalStateException("bug");
    assertSame(bug, failureOf(GrpcResults.<String>attemptAsync(answer -> answer.onError(bug))));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            GrpcResults.<String>attemptAsync(answer -> {
              throw new IllegalArgumentException("no request");
            }));
  }

  @Test
  void aCallWithoutAnAnswerFailsTheStage() {
    var plan = GrpcResults.<String>attemptAsync(StreamObserver::onCompleted);
    var empty = assertInstanceOf(IllegalStateException.class, failureOf(plan));
    assertEquals("The call completed without an answer", empty.getMessage());
  }

  @Test
  void rejectsNull() {
    assertThrows(NullPointerException.class, () -> GrpcResults.attemptAsync(null));
    var noAnswer =
        assertThrows(
            NullPointerException.class,
            () -> GrpcResults.<String>attemptAsync(answer -> answer.onNext(null)));
    assertEquals("answer", noAnswer.getMessage());
  }
}
