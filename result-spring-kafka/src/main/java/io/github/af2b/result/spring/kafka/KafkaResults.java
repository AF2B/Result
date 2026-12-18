package io.github.af2b.result.spring.kafka;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.jspecify.annotations.Nullable;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.BatchListenerFailedException;
import org.springframework.kafka.listener.BatchMessageListener;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.MessageListener;

/**
 * Lets Kafka listeners return a {@link Result}, and sends the records whose result is an error to a
 * dead-letter topic:
 *
 * {@snippet class=io.github.af2b.result.spring.kafka.snippets.KafkaSnippetsTest region=listener}
 *
 * <p>A listener that returns an error throws an {@link ErrorResultException}. The error handler of
 * {@link #deadLetters(KafkaOperations)} sends its record to the dead-letter topic at once, since
 * reading the same record again gives the same error, with the type of the error in the {@value
 * #ERROR_TYPE_HEADER} header. An exception is retried as before, and its record goes to the
 * dead-letter topic once the retries run out.
 *
 * @since 9
 */
public final class KafkaResults {

  /**
   * The header of a dead letter that holds the class name of the error. An error wrapped by {@link
   * ErrorContext} is named by the error it wraps.
   */
  public static final String ERROR_TYPE_HEADER = "result_error_type";

  /** The header of a dead letter that holds the description of the error, when one is given. */
  public static final String ERROR_HEADER = "result_error";

  private KafkaResults() {}

  /**
   * The value of a success, for a {@code @KafkaListener} method.
   *
   * @param result the result of handling a record
   * @param <T> type of the value
   * @return the value
   * @throws ErrorResultException when the result is an error
   */
  public static <T> T requireOk(Result<T, ?> result) {
    Objects.requireNonNull(result, "result");
    return switch (result) {
      case Result.Ok<T, ?>(var value) -> value;
      case Result.Err<T, ?>(var error) -> throw new ErrorResultException(error);
    };
  }

  /**
   * A record listener that handles each record into a result.
   *
   * @param handler handles one record
   * @param <K> type of the key
   * @param <V> type of the value
   * @return the listener, which throws {@link ErrorResultException} when the result is an error
   */
  public static <K, V> MessageListener<K, V> listener(
      Function<? super ConsumerRecord<K, V>, ? extends Result<?, ?>> handler) {
    Objects.requireNonNull(handler, "handler");
    return record -> requireOk(Objects.requireNonNull(handler.apply(record), "result"));
  }

  /**
   * A batch listener that handles each record of a batch into a result, in order, and stops at the
   * first error. It throws a {@link BatchListenerFailedException} that names the record of the
   * error, caused by an {@link ErrorResultException}: the error handler of {@link
   * #deadLetters(KafkaOperations)} then commits the records before it, sends that record to the
   * dead-letter topic at once, and delivers the records after it again.
   *
   * {@snippet class=io.github.af2b.result.spring.kafka.snippets.KafkaSnippetsTest
   * region=batchListener}
   *
   * @param handler handles one record
   * @param <K> type of the key
   * @param <V> type of the value
   * @return the batch listener
   */
  public static <K, V> BatchMessageListener<K, V> batchListener(
      Function<? super ConsumerRecord<K, V>, ? extends Result<?, ?>> handler) {
    Objects.requireNonNull(handler, "handler");
    return records -> handleInOrder(records, handler);
  }

  private static <K, V> void handleInOrder(
      List<ConsumerRecord<K, V>> records,
      Function<? super ConsumerRecord<K, V>, ? extends Result<?, ?>> handler) {
    for (var record : records) {
      var error = Objects.requireNonNull(handler.apply(record), "result").errorOptional();
      if (error.isPresent()) {
        var failure = new ErrorResultException(error.get());
        throw new BatchListenerFailedException(
            String.valueOf(failure.getMessage()), failure, record);
      }
    }
  }

  /**
   * An error handler that sends a record whose listener returned an error to the dead-letter topic
   * at once, with the class name of the error in the {@value #ERROR_TYPE_HEADER} header. The error
   * itself is not written, as it may hold personal data.
   *
   * @param template sends the dead letters, to the topic of the record with {@code -dlt} appended
   * @return the error handler, whose back-off for exceptions is the default of Spring
   */
  public static DefaultErrorHandler deadLetters(KafkaOperations<?, ?> template) {
    return deadLetters(template, error -> null);
  }

  /**
   * An error handler that sends a record whose listener returned an error to the dead-letter topic
   * at once, with the class name of the error in the {@value #ERROR_TYPE_HEADER} header and its
   * description in the {@value #ERROR_HEADER} header.
   *
   * @param template sends the dead letters, to the topic of the record with {@code -dlt} appended
   * @param describe describes an error for the people who read the dead letters, or gives {@code
   *     null} to write no description; leave out the personal data that the error may hold
   * @return the error handler, whose back-off for exceptions is the default of Spring
   */
  public static DefaultErrorHandler deadLetters(
      KafkaOperations<?, ?> template, Function<Object, @Nullable String> describe) {
    Objects.requireNonNull(template, "template");
    Objects.requireNonNull(describe, "describe");
    var recoverer = new DeadLetterPublishingRecoverer(template);
    recoverer.setHeadersFunction((record, exception) ->
        ErrorResultException.errorOf(exception)
            .map(error -> headers(error, describe))
            .orElse(null));
    var handler = new DefaultErrorHandler(recoverer);
    handler.addNotRetryableExceptions(ErrorResultException.class);
    return handler;
  }

  private static Headers headers(Object error, Function<Object, @Nullable String> describe) {
    var headers = new RecordHeaders();
    headers.add(ERROR_TYPE_HEADER, utf8(withoutContext(error).getClass().getName()));
    var description = describe.apply(error);
    if (description != null) {
      headers.add(ERROR_HEADER, utf8(description));
    }
    return headers;
  }

  // An ErrorContext is named by the error it wraps: a consumer of the dead letters sorts them by
  // the
  // kind of error, not by the steps that led to it.
  private static Object withoutContext(Object error) {
    Object named = error;
    while (named instanceof ErrorContext<?> context) {
      named = context.error();
    }
    return named;
  }

  private static byte[] utf8(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }
}
