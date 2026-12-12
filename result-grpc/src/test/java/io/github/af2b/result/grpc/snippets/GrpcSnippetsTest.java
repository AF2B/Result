package io.github.af2b.result.grpc.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.grpc.GrpcResults;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class GrpcSnippetsTest {

  sealed interface PlanError {
    record NotFound(String id) implements PlanError {}

    record Closed(String id) implements PlanError {}
  }

  private static Result<String, PlanError> findPlan(String id) {
    return id.equals("basic") ? Result.ok("Basic") : Result.err(new PlanError.NotFound(id));
  }

  // @start region="service"
  void getPlan(String id, StreamObserver<String> answer) {
    GrpcResults.complete(
        answer,
        findPlan(id),
        error ->
            switch (error) {
              case PlanError.NotFound notFound -> Status.NOT_FOUND;
              case PlanError.Closed closed -> Status.FAILED_PRECONDITION;
            });
  }

  // @end

  @Test
  void service() {
    var events = new ArrayList<String>();
    getPlan(
        "gold",
        new StreamObserver<>() {
          @Override
          public void onNext(String value) {
            events.add(value);
          }

          @Override
          public void onError(Throwable failure) {
            events.add(Status.fromThrowable(failure).getCode().name());
          }

          @Override
          public void onCompleted() {
            events.add("completed");
          }
        });
    assertEquals(List.of("NOT_FOUND"), events);
  }
}
