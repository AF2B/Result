package io.github.af2b.result.micrometer.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.micrometer.ResultMeter;
import io.github.af2b.result.micrometer.ResultObservation;
import io.micrometer.common.KeyValues;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class MicrometerSnippetsTest {

  sealed interface CloseError {
    record Late() implements CloseError {}

    record Discrepancy() implements CloseError {}
  }

  private static Result<String, CloseError> closeInvoice() {
    return Result.err(new CloseError.Late());
  }

  @Test
  void meter() {
    MeterRegistry registry = new SimpleMeterRegistry();
    // @start region="meter"
    ResultMeter<CloseError> closings = ResultMeter.of(registry, "billing.invoice.close");
    Result<String, CloseError> invoice = closings.record(closeInvoice());
    // billing.invoice.close{outcome=error, error=Late} = 1
    // @end
    assertEquals(
        1,
        registry
            .get("billing.invoice.close")
            .tag("outcome", "error")
            .tag("error", "Late")
            .counter()
            .count());
    assertEquals(Result.err(new CloseError.Late()), invoice);
  }

  @Test
  void observation() {
    List<Observation.Context> stopped = new ArrayList<>();
    ObservationRegistry registry = ObservationRegistry.create();
    registry
        .observationConfig()
        .observationHandler(
            new ObservationHandler<>() {
              @Override
              public void onStop(Observation.Context context) {
                stopped.add(context);
              }

              @Override
              public boolean supportsContext(Observation.Context context) {
                return true;
              }
            });
    // @start region="observation"
    ResultObservation<CloseError> closings =
        ResultObservation.of(registry, "billing.invoice.close");
    Result<String, CloseError> invoice = closings.observe(() -> closeInvoice());
    // timer billing.invoice.close{outcome=error, error.type=Late}, and a span with the same
    // attributes
    // @end
    assertEquals(
        KeyValues.of("outcome", "error", "error.type", "Late"),
        stopped.getFirst().getLowCardinalityKeyValues());
    assertEquals("billing.invoice.close", stopped.getFirst().getName());
    assertEquals(Result.err(new CloseError.Late()), invoice);
  }
}
