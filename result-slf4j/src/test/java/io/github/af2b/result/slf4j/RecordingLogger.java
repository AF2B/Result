package io.github.af2b.result.slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Marker;
import org.slf4j.event.KeyValuePair;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;
import org.slf4j.helpers.LegacyAbstractLogger;
import org.slf4j.spi.LoggingEventAware;

// A logger that keeps its events, with their key values, from a given level up.
// Never serialized; the base class of SLF4J is serializable.
@SuppressWarnings({"serial", "exports"})
public final class RecordingLogger extends LegacyAbstractLogger implements LoggingEventAware {

  public record Event(Level level, String message, Map<String, Object> keyValues) {}

  private final Level threshold;
  public final List<Event> events = new ArrayList<>();

  public RecordingLogger(Level threshold) {
    this.name = "recording";
    this.threshold = threshold;
  }

  @Override
  public void log(LoggingEvent event) {
    List<KeyValuePair> pairs =
        event.getKeyValuePairs() == null ? List.of() : event.getKeyValuePairs();
    events.add(
        new Event(
            event.getLevel(),
            event.getMessage(),
            pairs.stream().collect(Collectors.toMap(pair -> pair.key, pair -> pair.value))));
  }

  private boolean enabled(Level level) {
    return level.toInt() >= threshold.toInt();
  }

  @Override
  public boolean isTraceEnabled() {
    return enabled(Level.TRACE);
  }

  @Override
  public boolean isDebugEnabled() {
    return enabled(Level.DEBUG);
  }

  @Override
  public boolean isInfoEnabled() {
    return enabled(Level.INFO);
  }

  @Override
  public boolean isWarnEnabled() {
    return enabled(Level.WARN);
  }

  @Override
  public boolean isErrorEnabled() {
    return enabled(Level.ERROR);
  }

  @Override
  protected String getFullyQualifiedCallerName() {
    return RecordingLogger.class.getName();
  }

  @Override
  protected void handleNormalizedLoggingCall(
      Level level,
      @Nullable Marker marker,
      String messagePattern,
      @Nullable Object[] arguments,
      @Nullable Throwable throwable) {
    throw new AssertionError("events come through the fluent API");
  }
}
