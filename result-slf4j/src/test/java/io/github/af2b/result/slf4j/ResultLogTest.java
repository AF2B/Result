package io.github.af2b.result.slf4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

class ResultLogTest {

  private static final String MESSAGE = "invoice not closed";

  sealed interface CloseError {
    // Synthetic data: the document of a member, which must stay out of the logs.
    record InvalidDocument(String document) implements CloseError {}

    record Late() implements CloseError {}
  }

  enum Reason {
    NO_LINES
  }

  private final RecordingLogger logger = new RecordingLogger(Level.TRACE);
  private final ResultLog<CloseError> closings = ResultLog.of(logger, MESSAGE);

  @Test
  void logsTheTypeOfAnErrorAndNotItsContent() {
    var invalid = Result.<String, CloseError>err(new CloseError.InvalidDocument("000.000.000-00"));
    assertSame(invalid, closings.log(invalid));
    assertEquals(
        new RecordingLogger.Event(Level.WARN, MESSAGE, Map.of("error.type", "InvalidDocument")),
        logger.events.getFirst());
    assertEquals(1, logger.events.size());
  }

  @Test
  void aSuccessLogsNothing() {
    var closed = Result.<String, CloseError>ok("INV-1");
    assertSame(closed, closings.log(closed));
    assertTrue(logger.events.isEmpty());
  }

  @Test
  void namesAnEnumErrorByItsConstant() {
    ResultLog.<Reason>of(logger, MESSAGE).error(Reason.NO_LINES);
    assertEquals(Map.of("error.type", "NO_LINES"), logger.events.getFirst().keyValues());
  }

  @Test
  void namesAnErrorInAContextByTheErrorItWraps() {
    ResultLog.<ErrorContext<Reason>>of(logger, MESSAGE)
        .error(ErrorContext.of(Reason.NO_LINES, "reading lines").within("closing"));
    assertEquals(Map.of("error.type", "NO_LINES"), logger.events.getFirst().keyValues());
  }

  @Test
  void namesAnErrorOfAnAnonymousClassByItsClass() {
    var anonymous = new Object() {};
    ResultLog.of(logger, MESSAGE).error(anonymous);
    assertEquals(
        Map.of("error.type", anonymous.getClass().getName()), logger.events.getFirst().keyValues());
  }

  @Test
  void logsAtAnotherLevel() {
    closings.atLevel(Level.INFO).error(new CloseError.Late());
    assertEquals(Level.INFO, logger.events.getFirst().level());
  }

  @Test
  void namesErrorsWithAFunction() {
    closings
        .namingErrors(error -> "closing." + error.getClass().getSimpleName())
        .error(new CloseError.Late());
    assertEquals(Map.of("error.type", "closing.Late"), logger.events.getFirst().keyValues());
  }

  @Test
  void addsTheDetailThatTheFunctionGives() {
    closings
        .withDetail(error ->
            error instanceof CloseError.InvalidDocument invalid
                ? "document ending in " + invalid.document().substring(12)
                : "none")
        .error(new CloseError.InvalidDocument("000.000.000-00"));
    assertEquals(
        Map.of("error.type", "InvalidDocument", "error.detail", "document ending in 00"),
        logger.events.getFirst().keyValues());
  }

  @Test
  void aDisabledLevelRunsNoFunction() {
    var quiet = new RecordingLogger(Level.ERROR);
    ResultLog.<CloseError>of(quiet, MESSAGE)
        .namingErrors(error -> {
          throw new AssertionError("named");
        })
        .withDetail(error -> {
          throw new AssertionError("detailed");
        })
        .error(new CloseError.Late());
    assertTrue(quiet.events.isEmpty());
  }

  @Test
  void anEnabledLevelLogs() {
    var errorsOnly = new RecordingLogger(Level.ERROR);
    ResultLog.<CloseError>of(errorsOnly, MESSAGE).atLevel(Level.ERROR).error(new CloseError.Late());
    assertEquals(Level.ERROR, errorsOnly.events.getFirst().level());
  }

  @Test
  void theFunctionsMustGiveAText() {
    var unnamed =
        assertThrows(
            NullPointerException.class,
            () -> closings.namingErrors(error -> null).error(new CloseError.Late()));
    assertEquals("error type", unnamed.getMessage());
    var undetailed =
        assertThrows(
            NullPointerException.class,
            () -> closings.withDetail(error -> null).error(new CloseError.Late()));
    assertEquals("detail", undetailed.getMessage());
  }

  @Test
  void aLogIsImmutable() {
    closings.atLevel(Level.INFO);
    closings.withDetail(error -> "detail");
    closings.namingErrors(error -> "type");
    closings.error(new CloseError.Late());
    assertEquals(
        new RecordingLogger.Event(Level.WARN, MESSAGE, Map.of("error.type", "Late")),
        logger.events.getFirst());
  }

  @Test
  void rejectsMissingArguments() {
    assertThrows(NullPointerException.class, () -> ResultLog.of(null, MESSAGE));
    assertThrows(NullPointerException.class, () -> ResultLog.of(logger, null));
    assertThrows(NullPointerException.class, () -> closings.atLevel(null));
    assertThrows(NullPointerException.class, () -> closings.namingErrors(null));
    assertThrows(NullPointerException.class, () -> closings.withDetail(null));
    assertThrows(NullPointerException.class, () -> closings.log(null));
    assertThrows(NullPointerException.class, () -> closings.error(null));
  }
}
