package io.github.af2b.result.grpc;

import io.github.af2b.result.Result;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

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

  private static Status failure(Status status) {
    Objects.requireNonNull(status, "status");
    if (status.isOk()) {
      throw new IllegalArgumentException("An error must not map to the OK status.");
    }
    return status;
  }
}
