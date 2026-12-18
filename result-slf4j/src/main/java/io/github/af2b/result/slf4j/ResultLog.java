package io.github.af2b.result.slf4j;

import io.github.af2b.result.Result;
import java.util.Objects;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.event.Level;

/**
 * Logs the errors of results as structured SLF4J events, which name the type of the error and leave
 * its content out unless asked:
 *
 * {@snippet class=io.github.af2b.result.slf4j.snippets.Slf4jSnippetsTest region=log}
 *
 * <p>An error often holds what a person typed or what a record says about them: a document number,
 * a name, a diagnosis. Its {@code toString}, which a record writes field by field, would put all of
 * that in the logs. So an event holds the message and the key {@value #ERROR_TYPE_KEY}, the name of
 * an enum constant or the simple name of the class of the error, and nothing else of it. {@link
 * #withDetail} adds the key {@value #ERROR_DETAIL_KEY}, with the text that a function gives: the
 * function decides what may be read, such as an identifier with its digits masked.
 *
 * <p>The keys reach the logging backend as SLF4J key values, outside the message: Logback prints
 * them with {@code %kvp} and writes them as fields in its JSON encoders. A log is immutable; each
 * method that changes it returns a new one, so one constant can serve a whole class.
 *
 * @param <E> type of the errors
 * @since 9
 */
public final class ResultLog<E> {

  /** Key of the type of the error. */
  public static final String ERROR_TYPE_KEY = "error.type";

  /** Key of the text that {@link #withDetail} gives for an error. */
  public static final String ERROR_DETAIL_KEY = "error.detail";

  private final Logger logger;
  private final String message;
  private final Level level;
  private final Function<? super E, String> errorType;
  private final @Nullable Function<? super E, String> detail;

  private ResultLog(
      Logger logger,
      String message,
      Level level,
      Function<? super E, String> errorType,
      @Nullable Function<? super E, String> detail) {
    this.logger = logger;
    this.message = message;
    this.level = level;
    this.errorType = errorType;
    this.detail = detail;
  }

  /**
   * Logs errors at {@code WARN}, with their type only.
   *
   * @param logger where the events go
   * @param message the message of every event, such as {@code "invoice not closed"}
   * @param <E> type of the errors
   * @return the log
   */
  public static <E> ResultLog<E> of(Logger logger, String message) {
    return new ResultLog<>(
        Objects.requireNonNull(logger, "logger"),
        Objects.requireNonNull(message, "message"),
        Level.WARN,
        ErrorTypes::typeOf,
        null);
  }

  /**
   * Logs at another level, such as {@code INFO} for errors that are part of the normal flow.
   *
   * @param level the level of the events
   * @return a log that logs at that level
   */
  public ResultLog<E> atLevel(Level level) {
    return new ResultLog<>(
        logger, message, Objects.requireNonNull(level, "level"), errorType, detail);
  }

  /**
   * Names the type of an error with a function, such as a code of a closed set of errors.
   *
   * @param errorType names the type of an error; never its content
   * @return a log that names errors with that function
   */
  public ResultLog<E> namingErrors(Function<? super E, String> errorType) {
    return new ResultLog<>(
        logger, message, level, Objects.requireNonNull(errorType, "errorType"), detail);
  }

  /**
   * Adds a text about each error under {@value #ERROR_DETAIL_KEY}.
   *
   * @param detail gives the text that may be logged about an error, with personal data left out or
   *     masked
   * @return a log that adds that text
   */
  public ResultLog<E> withDetail(Function<? super E, String> detail) {
    return new ResultLog<>(
        logger, message, level, errorType, Objects.requireNonNull(detail, "detail"));
  }

  /**
   * Logs the error of a result, if it holds one, and returns the result as it is.
   *
   * @param result the result
   * @param <T> type of the value
   * @param <F> type of the error
   * @return {@code result}
   * @throws NullPointerException if the type or the detail of the error is {@code null}
   */
  public <T, F extends E> Result<T, F> log(Result<T, F> result) {
    Objects.requireNonNull(result, "result");
    // A fold, not a switch: javac 21 crashes on a record pattern whose error type is a type
    // variable.
    return result.fold(
        value -> result,
        failure -> {
          error(failure);
          return result;
        });
  }

  /**
   * Logs an error. The functions run only when the level is enabled.
   *
   * @param error the error
   * @throws NullPointerException if the type or the detail of the error is {@code null}
   */
  public void error(E error) {
    Objects.requireNonNull(error, "error");
    if (!logger.isEnabledForLevel(level)) {
      return;
    }
    var event =
        logger
            .atLevel(level)
            .addKeyValue(
                ERROR_TYPE_KEY, Objects.requireNonNull(errorType.apply(error), "error type"));
    if (detail != null) {
      event =
          event.addKeyValue(
              ERROR_DETAIL_KEY, Objects.requireNonNull(detail.apply(error), "detail"));
    }
    event.log(message);
  }
}
