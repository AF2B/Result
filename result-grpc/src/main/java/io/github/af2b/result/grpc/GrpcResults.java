package io.github.af2b.result.grpc;

import io.github.af2b.result.Result;
import io.grpc.Status;
import io.grpc.StatusException;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Turns a result into the answer of a gRPC call, and a failed call into a result:
 *
 * {@snippet class=io.github.af2b.result.grpc.snippets.GrpcSnippetsTest region=service}
 *
 * @since 7
 */
public final class GrpcResults {

  private GrpcResults() {}

  /**
   * Answers a unary call: a success sends its value and completes the call; an error fails the call
   * with the status it maps to.
   *
   * @param observer the observer of the call
   * @param result the answer
   * @param toStatus gives the status of an error, such as {@code NOT_FOUND}; never {@code OK}
   * @param <T> type of the value
   * @param <E> type of the error
   * @throws IllegalArgumentException if the error maps to {@code OK}, which would tell the client
   *     the call succeeded without a value
   * @throws NullPointerException if an argument is {@code null} or the error maps to {@code null}
   */
  public static <T, E> void complete(
      StreamObserver<? super T> observer,
      Result<? extends T, ? extends E> result,
      Function<? super E, Status> toStatus) {
    Objects.requireNonNull(observer, "observer");
    Objects.requireNonNull(result, "result");
    Objects.requireNonNull(toStatus, "toStatus");
    switch (result) {
      case Result.Ok<? extends T, ? extends E>(var value) -> {
        observer.onNext(value);
        observer.onCompleted();
      }
      case Result.Err<? extends T, ? extends E>(var error) ->
          observer.onError(failure(toStatus.apply(error)).asRuntimeException());
    }
  }

  /**
   * Makes a blocking call and reads a failure as an error. Other exceptions pass through.
   *
   * @param call the call, such as {@code () -> stub.getPlan(request)}
   * @param <T> type of the answer
   * @return the answer, or the status the call failed with
   * @throws NullPointerException if the call is {@code null} or answers {@code null}
   */
  public static <T> Result<T, Status> attempt(Supplier<? extends T> call) {
    Objects.requireNonNull(call, "call");
    try {
      return Result.ok(Objects.requireNonNull(call.get(), "answer"));
    } catch (StatusRuntimeException failed) {
      return Result.err(failed.getStatus());
    }
  }

  /**
   * Makes a unary call with an asynchronous stub and gives its answer as a result, without holding
   * a thread while it waits: the value of the call, or the status of a failed call as an error.
   *
   * {@snippet class=io.github.af2b.result.grpc.snippets.GrpcSnippetsTest region=client}
   *
   * @param call starts the call with the observer it gets, such as {@code answer ->
   *     stub.getPlan(request, answer)}
   * @param <T> type of the answer
   * @return a stage that completes with the answer, or with the status of a failed call; it fails
   *     when the call fails with an exception that carries no status, or completes without an
   *     answer
   * @throws NullPointerException if {@code call} is {@code null}
   * @since 9
   */
  public static <T> CompletionStage<Result<T, Status>> attemptAsync(
      Consumer<? super StreamObserver<T>> call) {
    Objects.requireNonNull(call, "call");
    var answer = new CompletableFuture<Result<T, Status>>();
    var observer = new UnaryAnswer<T>(answer);
    try {
      call.accept(observer);
    } catch (StatusRuntimeException failed) {
      observer.onError(failed);
    }
    return answer;
  }

  // Completes a stage with the answer of a unary call. gRPC calls an observer from one thread at a
  // time, each call seeing what the previous one wrote.
  private static final class UnaryAnswer<T> implements StreamObserver<T> {
    private final CompletableFuture<Result<T, Status>> answer;
    private @Nullable T value;

    UnaryAnswer(CompletableFuture<Result<T, Status>> answer) {
      this.answer = answer;
    }

    @Override
    public void onNext(T next) {
      value = Objects.requireNonNull(next, "answer");
    }

    @Override
    public void onError(Throwable failure) {
      switch (failure) {
        case StatusRuntimeException failed -> answer.complete(Result.err(failed.getStatus()));
        case StatusException failed -> answer.complete(Result.err(failed.getStatus()));
        default -> answer.completeExceptionally(failure);
      }
    }

    @Override
    public void onCompleted() {
      var received = value;
      if (received == null) {
        answer.completeExceptionally(
            new IllegalStateException("The call completed without an answer"));
      } else {
        answer.complete(Result.ok(received));
      }
    }
  }

  private static Status failure(Status status) {
    Objects.requireNonNull(status, "status");
    if (status.isOk()) {
      throw new IllegalArgumentException("An error must not map to the OK status.");
    }
    return status;
  }
}
