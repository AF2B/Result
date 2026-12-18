package io.github.af2b.result.micrometer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

class ResultMeterTest {

  private static final String NAME = "billing.invoice.close";

  sealed interface CloseError {
    record Late() implements CloseError {}

    enum Blocked implements CloseError {
      OPEN_DISCREPANCY {
        @Override
        public String toString() {
          return "an open discrepancy";
        }
      }
    }
  }

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();

  private double count(String outcome, String error) {
    var counter =
        registry
            .find(NAME)
            .tag(ResultMeter.OUTCOME_TAG, outcome)
            .tag(ResultMeter.ERROR_TAG, error)
            .counter();
    return counter == null ? 0 : counter.count();
  }

  @Test
  void countsByOutcomeAndErrorType() {
    ResultMeter<CloseError> meter = ResultMeter.of(registry, NAME);
    meter.record(Result.<String, CloseError>ok("a"));
    meter.record(Result.<String, CloseError>ok("b"));
    meter.record(Result.<String, CloseError>err(new CloseError.Late()));
    meter.record(Result.<String, CloseError.Blocked>err(CloseError.Blocked.OPEN_DISCREPANCY));
    assertEquals(2, count(ResultMeter.SUCCESS, ResultMeter.NO_ERROR));
    assertEquals(1, count(ResultMeter.FAILURE, "Late"));
    assertEquals(1, count(ResultMeter.FAILURE, "OPEN_DISCREPANCY"));
  }

  @Test
  void namesAnonymousClassesInFull() {
    ResultMeter<Object> meter = ResultMeter.of(registry, NAME);
    var anonymous = new Object() {};
    meter.record(Result.err(anonymous));
    assertEquals(1, count(ResultMeter.FAILURE, anonymous.getClass().getName()));
  }

  @Test
  void namesAnErrorInAContextByTheErrorItWraps() {
    ResultMeter<Object> meter = ResultMeter.of(registry, NAME);
    meter.record(Result.err(ErrorContext.of(new CloseError.Late(), "closing").within("billing")));
    meter.record(
        Result.err(
            ErrorContext.of(
                ErrorContext.of(CloseError.Blocked.OPEN_DISCREPANCY, "reading"), "closing")));
    assertEquals(1, count(ResultMeter.FAILURE, "Late"));
    assertEquals(1, count(ResultMeter.FAILURE, "OPEN_DISCREPANCY"));
  }

  @Test
  void namesWithAFunction() {
    ResultMeter<CloseError> meter = ResultMeter.of(registry, NAME, error -> "closing");
    meter.record(Result.<String, CloseError>err(new CloseError.Late()));
    assertEquals(1, count(ResultMeter.FAILURE, "closing"));
  }

  @Test
  void givesTheResultBack() {
    ResultMeter<CloseError> meter = ResultMeter.of(registry, NAME);
    Result<String, CloseError> result = Result.ok("a");
    assertSame(result, meter.record(result));
  }

  @Test
  void rejectsNull() {
    assertThrows(NullPointerException.class, () -> ResultMeter.of(null, NAME));
    assertThrows(NullPointerException.class, () -> ResultMeter.of(registry, null));
    assertThrows(NullPointerException.class, () -> ResultMeter.of(registry, NAME, null));
    ResultMeter<String> unnamed = ResultMeter.of(registry, NAME, error -> null);
    assertThrows(NullPointerException.class, () -> unnamed.record(Result.err("x")));
    assertThrows(NullPointerException.class, () -> unnamed.record(null));
  }
}
