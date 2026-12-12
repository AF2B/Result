package io.github.af2b.result.grpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.af2b.result.Result;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class GrpcResultsTest {

  record NotFound(int id) {}

  private static Status toStatus(NotFound error) {
    return Status.NOT_FOUND.withDescription("plan " + error.id());
  }

  // Writes down what the call received.
  private static final class Recorder implements StreamObserver<String> {
    private final List<String> events = new ArrayList<>();

    @Override
    public void onNext(String value) {
      events.add("next " + value);
    }

    @Override
    public void onError(Throwable failure) {
      var status = Status.fromThrowable(failure);
      events.add("error " + status.getCode() + " " + status.getDescription());
    }

    @Override
    public void onCompleted() {
      events.add("completed");
    }
  }

  @Test
  void sendsTheValueAndCompletes() {
    var recorder = new Recorder();
    GrpcResults.complete(recorder, Result.<String, NotFound>ok("basic"), GrpcResultsTest::toStatus);
    assertEquals(List.of("next basic", "completed"), recorder.events);
  }

  @Test
  void failsWithTheStatusOfTheError() {
    var recorder = new Recorder();
    GrpcResults.complete(
        recorder, Result.<String, NotFound>err(new NotFound(7)), GrpcResultsTest::toStatus);
    assertEquals(List.of("error NOT_FOUND plan 7"), recorder.events);
  }

  @Test
  void refusesAnErrorMappedToOk() {
    var recorder = new Recorder();
    Result<String, NotFound> failure = Result.err(new NotFound(7));
    assertThrows(
        IllegalArgumentException.class,
        () -> GrpcResults.complete(recorder, failure, error -> Status.OK));
    assertThrows(
        NullPointerException.class, () -> GrpcResults.complete(recorder, failure, error -> null));
    assertEquals(List.of(), recorder.events);
  }

  @Test
  void readsAFailedCallAsAnError() {
    assertEquals(Result.ok("basic"), GrpcResults.attempt(() -> "basic"));
    Result<String, Status> failed =
        GrpcResults.attempt(() -> {
          throw new StatusRuntimeException(Status.UNAVAILABLE);
        });
    assertEquals(Status.Code.UNAVAILABLE, failed.errorOptional().orElseThrow().getCode());
    assertThrows(
        IllegalStateException.class,
        () ->
            GrpcResults.attempt(() -> {
              throw new IllegalStateException("bug");
            }));
  }

  @Test
  void rejectsNull() {
    var recorder = new Recorder();
    Result<String, NotFound> success = Result.ok("a");
    assertThrows(
        NullPointerException.class,
        () -> GrpcResults.complete(null, success, GrpcResultsTest::toStatus));
    assertThrows(
        NullPointerException.class,
        () -> GrpcResults.complete(recorder, null, GrpcResultsTest::toStatus));
    assertThrows(NullPointerException.class, () -> GrpcResults.complete(recorder, success, null));
    assertThrows(NullPointerException.class, () -> GrpcResults.attempt(null));
    assertThrows(NullPointerException.class, () -> GrpcResults.attempt(() -> null));
    assertEquals(List.of(), recorder.events);
  }
}
