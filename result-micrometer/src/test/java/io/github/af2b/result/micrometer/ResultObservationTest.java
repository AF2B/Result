package io.github.af2b.result.micrometer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.Result;
import io.micrometer.common.KeyValue;
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ResultObservationTest {

  private static final String NAME = "billing.invoice.close";

  sealed interface CloseError {
    record Late() implements CloseError {}

    record Discrepancy() implements CloseError {}
  }

  enum Reason {
    NO_LINES
  }

  // Keeps the contexts of the observations that stopped, and whether one is running.
  static final class Recorder implements ObservationHandler<Observation.Context> {
    final List<Observation.Context> stopped = new ArrayList<>();
    int running;

    @Override
    public void onStart(Observation.Context context) {
      running++;
    }

    @Override
    public void onStop(Observation.Context context) {
      running--;
      stopped.add(context);
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
      return true;
    }

    Map<String, String> tags() {
      return stopped.getLast().getLowCardinalityKeyValues().stream()
          .collect(Collectors.toMap(KeyValue::getKey, KeyValue::getValue));
    }
  }

  private final Recorder recorder = new Recorder();
  private final ObservationRegistry registry = ObservationRegistry.create();

  {
    registry.observationConfig().observationHandler(recorder);
  }

  private final ResultObservation<CloseError> closings = ResultObservation.of(registry, NAME);

  @Test
  void tagsASuccess() {
    var invoice = closings.<String, CloseError>observe(() -> Result.ok("INV-1"));
    assertEquals(Result.ok("INV-1"), invoice);
    assertEquals(Map.of("outcome", "success", "error.type", "none"), recorder.tags());
    assertEquals(NAME, recorder.stopped.getLast().getName());
    assertNull(recorder.stopped.getLast().getError());
    assertEquals(0, recorder.running);
  }

  @Test
  void tagsAnErrorWithoutFailingTheObservation() {
    closings.observe(() -> Result.<String, CloseError>err(new CloseError.Late()));
    assertEquals(Map.of("outcome", "error", "error.type", "Late"), recorder.tags());
    assertNull(recorder.stopped.getLast().getError());
  }

  @Test
  void namesAnEnumErrorByItsConstant() {
    ResultObservation.<Reason>of(registry, NAME)
        .observe(() -> Result.<String, Reason>err(Reason.NO_LINES));
    assertEquals("NO_LINES", recorder.tags().get("error.type"));
  }

  @Test
  void namesAnErrorWithAFunction() {
    ResultObservation.<CloseError>of(
            registry, NAME, error -> "closing." + error.getClass().getSimpleName())
        .observe(() -> Result.<String, CloseError>err(new CloseError.Discrepancy()));
    assertEquals("closing.Discrepancy", recorder.tags().get("error.type"));
  }

  @Test
  void theStepRunsInTheScopeOfTheObservation() {
    var current =
        closings.observe(() ->
            Result.<String, CloseError>ok(registry.getCurrentObservation().getContext().getName()));
    assertEquals(Result.ok(NAME), current);
    assertNull(registry.getCurrentObservation());
  }

  @Test
  void anExceptionFailsTheObservation() {
    var failure = new IllegalStateException("database down");
    var thrown =
        assertThrows(
            IllegalStateException.class,
            () ->
                closings.<String, CloseError>observe(() -> {
                  throw failure;
                }));
    assertSame(failure, thrown);
    assertSame(failure, recorder.stopped.getLast().getError());
    assertEquals(0, recorder.running);
  }

  @Test
  void theStepAndTheNamerMustGiveAValue() {
    var noResult =
        assertThrows(
            NullPointerException.class, () -> closings.<String, CloseError>observe(() -> null));
    assertEquals("result", noResult.getMessage());
    var unnamed =
        assertThrows(
            NullPointerException.class,
            () ->
                ResultObservation.<CloseError>of(registry, NAME, error -> null)
                    .observe(() -> Result.<String, CloseError>err(new CloseError.Late())));
    assertEquals("error type", unnamed.getMessage());
  }

  @Test
  void anAsynchronousStepStopsWhenItCompletes() {
    var pending = new CompletableFuture<Result<String, CloseError>>();
    var stage = closings.observeAsync(() -> pending);
    assertEquals(1, recorder.running);
    assertNull(registry.getCurrentObservation());
    pending.complete(Result.err(new CloseError.Late()));
    assertEquals(Result.err(new CloseError.Late()), stage.toCompletableFuture().join());
    assertEquals(Map.of("outcome", "error", "error.type", "Late"), recorder.tags());
    assertEquals(0, recorder.running);
  }

  @Test
  void anAsynchronousStepStartsInTheScopeOfTheObservation() {
    var stage =
        closings.<String, CloseError>observeAsync(() ->
            CompletableFuture.completedFuture(
                Result.ok(registry.getCurrentObservation().getContext().getName())));
    assertEquals(Result.ok(NAME), stage.toCompletableFuture().join());
    assertEquals(Map.of("outcome", "success", "error.type", "none"), recorder.tags());
  }

  @Test
  void aFailedStageFailsTheObservation() {
    var failure = new IOException("timeout");
    var stage =
        closings.<String, CloseError>observeAsync(() -> CompletableFuture.failedFuture(failure));
    var thrown = assertThrows(CompletionException.class, () -> stage.toCompletableFuture().join());
    assertSame(failure, thrown.getCause());
    assertSame(failure, recorder.stopped.getLast().getError());
    assertEquals(0, recorder.running);
  }

  @Test
  void aStageThatFailsWithACompletionExceptionKeepsIt() {
    var failure = new CompletionException(new IOException("timeout"));
    var pending = new CompletableFuture<Result<String, CloseError>>();
    var stage = closings.observeAsync(() -> pending.thenApply(result -> result));
    pending.completeExceptionally(failure.getCause());
    var thrown = assertThrows(CompletionException.class, () -> stage.toCompletableFuture().join());
    assertSame(failure.getCause(), thrown.getCause());
    assertFalse(thrown.getCause() instanceof CompletionException);
  }

  @Test
  void anAsynchronousStepThatThrowsFailsTheObservation() {
    var failure = new IllegalStateException("pool closed");
    var thrown =
        assertThrows(
            IllegalStateException.class,
            () ->
                closings.<String, CloseError>observeAsync(() -> {
                  throw failure;
                }));
    assertSame(failure, thrown);
    assertSame(failure, recorder.stopped.getLast().getError());
    assertEquals(0, recorder.running);
    var noStage =
        assertThrows(
            NullPointerException.class,
            () -> closings.<String, CloseError>observeAsync(() -> null));
    assertEquals("stage", noStage.getMessage());
    assertNull(registry.getCurrentObservation());
  }

  // The constructor that Micrometer deprecates is the one that its oldest supported version has.
  @SuppressWarnings("deprecation")
  @Test
  void theTagsBecomeTheTagsOfATimer() {
    var meters = new SimpleMeterRegistry();
    var observations = ObservationRegistry.create();
    observations.observationConfig().observationHandler(new DefaultMeterObservationHandler(meters));
    ResultObservation.<CloseError>of(observations, NAME)
        .observe(() -> Result.<String, CloseError>err(new CloseError.Late()));
    assertEquals(
        1, meters.get(NAME).tag("outcome", "error").tag("error.type", "Late").timer().count());
  }

  @Test
  void aRegistryThatObservesNothingStillRunsTheStep() {
    var noop = ResultObservation.<CloseError>of(ObservationRegistry.NOOP, NAME);
    assertEquals(Result.ok("INV-1"), noop.<String, CloseError>observe(() -> Result.ok("INV-1")));
    assertTrue(recorder.stopped.isEmpty());
  }

  @Test
  void rejectsMissingArguments() {
    assertThrows(NullPointerException.class, () -> ResultObservation.of(null, NAME));
    assertThrows(NullPointerException.class, () -> ResultObservation.of(registry, null));
    assertThrows(NullPointerException.class, () -> ResultObservation.of(registry, NAME, null));
    assertThrows(NullPointerException.class, () -> closings.observe(null));
    assertThrows(NullPointerException.class, () -> closings.observeAsync(null));
  }
}
