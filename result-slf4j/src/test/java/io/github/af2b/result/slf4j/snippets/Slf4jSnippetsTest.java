package io.github.af2b.result.slf4j.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.slf4j.RecordingLogger;
import io.github.af2b.result.slf4j.ResultLog;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.event.Level;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class Slf4jSnippetsTest {

  sealed interface CloseError {
    // Synthetic data.
    record InvalidDocument(String document) implements CloseError {}
  }

  private static Result<String, CloseError> closeInvoice() {
    return Result.err(new CloseError.InvalidDocument("000.000.000-00"));
  }

  @Test
  void log() {
    var recording = new RecordingLogger(Level.INFO);
    Logger logger = recording;
    // @start region="log"
    ResultLog<CloseError> closings = ResultLog.of(logger, "invoice not closed");
    Result<String, CloseError> invoice = closings.log(closeInvoice());
    // WARN invoice not closed, error.type=InvalidDocument; the document stays out
    // @end
    assertEquals(
        new RecordingLogger.Event(
            Level.WARN, "invoice not closed", Map.of("error.type", "InvalidDocument")),
        recording.events.getFirst());
    assertEquals(closeInvoice(), invoice);
  }
}
