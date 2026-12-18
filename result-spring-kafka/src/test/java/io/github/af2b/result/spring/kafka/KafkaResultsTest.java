package io.github.af2b.result.spring.kafka;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.MockConsumer;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.BatchListenerFailedException;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.KafkaMessageListenerContainer;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.kafka.mock.MockConsumerFactory;
import org.springframework.kafka.mock.MockProducerFactory;

class KafkaResultsTest {

  private static final String TOPIC = "movements";

  record InvalidLine(int line, String reason) {}

  // The template closes its producer after each send, so each send gets a producer of its own.
  private final List<MockProducer<String, String>> producers = new ArrayList<>();
  private final KafkaTemplate<String, String> template =
      new KafkaTemplate<>(
          new MockProducerFactory<>(() -> {
            var producer =
                new MockProducer<>(true, null, new StringSerializer(), new StringSerializer());
            producers.add(producer);
            return producer;
          }));
  private final MockConsumer<String, String> consumer = new MockConsumer<>("earliest");
  private final KafkaMessageListenerContainer<String, String> container =
      new KafkaMessageListenerContainer<>(
          new MockConsumerFactory<>(() -> consumer), new ContainerProperties(TOPIC));
  private final ConsumerRecord<String, String> record =
      new ConsumerRecord<>(TOPIC, 0, 42L, "M-001", "INC;M-001;BASIC");

  private List<ProducerRecord<String, String>> letters() {
    return producers.stream().flatMap(producer -> producer.history().stream()).toList();
  }

  private static Exception failed(Throwable cause) {
    return new ListenerExecutionFailedException("Listener failed", cause);
  }

  private static String header(ProducerRecord<?, ?> letter, String name) {
    var header = letter.headers().lastHeader(name);
    return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
  }

  @Test
  void requireOkGivesTheValue() {
    assertEquals("M-001", KafkaResults.requireOk(Result.ok("M-001")));
  }

  @Test
  void requireOkThrowsTheError() {
    var error = new InvalidLine(3, "no plan");
    var thrown =
        assertThrows(ErrorResultException.class, () -> KafkaResults.requireOk(Result.err(error)));
    assertSame(error, thrown.error());
    assertEquals(
        "The listener returned an error of type " + InvalidLine.class.getName(),
        thrown.getMessage());
    assertEquals(0, thrown.getStackTrace().length);
    assertNull(thrown.getCause());
  }

  @Test
  void theExceptionNeedsAnError() {
    var thrown = assertThrows(NullPointerException.class, () -> new ErrorResultException(null));
    assertEquals("error", thrown.getMessage());
    assertThrows(NullPointerException.class, () -> KafkaResults.requireOk(null));
  }

  @Test
  void errorOfFindsTheErrorAmongTheCauses() {
    var error = new InvalidLine(3, "no plan");
    var exception = new ErrorResultException(error);
    assertEquals(Optional.of(error), ErrorResultException.errorOf(exception));
    assertEquals(Optional.of(error), ErrorResultException.errorOf(failed(exception)));
    assertEquals(Optional.empty(), ErrorResultException.errorOf(failed(new IOException("disk"))));
    assertEquals(Optional.empty(), ErrorResultException.errorOf(null));
  }

  @Test
  void theListenerHandlesEachRecord() {
    var listener =
        KafkaResults.<String, String>listener(received ->
            received.key().equals("M-001")
                ? Result.ok(received.value())
                : Result.err(new InvalidLine(1, "unknown member")));
    assertDoesNotThrow(() -> listener.onMessage(record));
    var other = new ConsumerRecord<>(TOPIC, 0, 43L, "M-999", "INC;M-999;BASIC");
    var thrown = assertThrows(ErrorResultException.class, () -> listener.onMessage(other));
    assertEquals(new InvalidLine(1, "unknown member"), thrown.error());
  }

  @Test
  void theListenerNeedsAResult() {
    var listener = KafkaResults.<String, String>listener(received -> null);
    var thrown = assertThrows(NullPointerException.class, () -> listener.onMessage(record));
    assertEquals("result", thrown.getMessage());
    assertThrows(NullPointerException.class, () -> KafkaResults.listener(null));
  }

  @Test
  void anErrorGoesToTheDeadLetterTopicAtOnce() {
    DefaultErrorHandler handler = KafkaResults.deadLetters(template);
    var recovered =
        handler.handleOne(
            failed(new ErrorResultException(new InvalidLine(3, "no plan"))),
            record,
            consumer,
            container);
    assertTrue(recovered);
    assertEquals(1, letters().size());
    var letter = letters().getFirst();
    assertEquals("movements-dlt", letter.topic());
    assertEquals("M-001", letter.key());
    assertEquals("INC;M-001;BASIC", letter.value());
    assertEquals(InvalidLine.class.getName(), header(letter, KafkaResults.ERROR_TYPE_HEADER));
    assertNull(header(letter, KafkaResults.ERROR_HEADER));
  }

  @Test
  void anErrorInAContextIsNamedByTheErrorItWraps() {
    var handler = KafkaResults.deadLetters(template, error -> error.toString());
    var error = ErrorContext.of(new InvalidLine(3, "no plan"), "parsing").within("applying");
    assertTrue(
        handler.handleOne(failed(new ErrorResultException(error)), record, consumer, container));
    var letter = letters().getFirst();
    assertEquals(InvalidLine.class.getName(), header(letter, KafkaResults.ERROR_TYPE_HEADER));
    assertEquals(error.toString(), header(letter, KafkaResults.ERROR_HEADER));
  }

  @Test
  void theDescriptionOfTheErrorGoesInAHeader() {
    var handler =
        KafkaResults.deadLetters(
            template,
            error ->
                error instanceof InvalidLine(var line, var reason)
                    ? "line " + line + ": " + reason
                    : null);
    assertTrue(
        handler.handleOne(
            failed(new ErrorResultException(new InvalidLine(3, "no plan"))),
            record,
            consumer,
            container));
    var next = new ConsumerRecord<>(TOPIC, 0, 43L, "M-002", "EXC;M-002");
    assertTrue(
        handler.handleOne(failed(new ErrorResultException("other")), next, consumer, container));
    var described = letters().get(0);
    assertEquals("line 3: no plan", header(described, KafkaResults.ERROR_HEADER));
    var undescribed = letters().get(1);
    assertEquals(String.class.getName(), header(undescribed, KafkaResults.ERROR_TYPE_HEADER));
    assertNull(header(undescribed, KafkaResults.ERROR_HEADER));
  }

  @Test
  void anExceptionIsRetriedBeforeItGoesToTheDeadLetterTopic() {
    var handler = KafkaResults.deadLetters(template);
    var exception = failed(new IOException("disk"));
    var attempts = 1;
    while (!handler.handleOne(exception, record, consumer, container)) {
      attempts++;
    }
    assertEquals(10, attempts);
    assertEquals(1, letters().size());
    var letter = letters().getFirst();
    assertNull(header(letter, KafkaResults.ERROR_TYPE_HEADER));
    assertFalse(letter.headers().toArray().length == 0);
  }

  private ConsumerRecord<String, String> line(long offset, String value) {
    return new ConsumerRecord<>(TOPIC, 0, offset, "M-00" + offset, value);
  }

  private static Result<String, InvalidLine> parse(ConsumerRecord<String, String> record) {
    return record.value().isBlank()
        ? Result.err(new InvalidLine((int) record.offset(), "blank"))
        : Result.ok(record.value());
  }

  @Test
  void theBatchListenerHandlesEveryRecordInOrder() {
    var handled = new ArrayList<String>();
    KafkaResults.<String, String>batchListener(record -> parse(record).peek(handled::add))
        .onMessage(List.of(line(0, "INC"), line(1, "EXC"), line(2, "ALT")));
    assertEquals(List.of("INC", "EXC", "ALT"), handled);
  }

  @Test
  void theBatchListenerStopsAtTheRecordOfTheFirstError() {
    var handled = new ArrayList<String>();
    var blank = line(1, " ");
    var listener =
        KafkaResults.<String, String>batchListener(record -> parse(record).peek(handled::add));
    var failed =
        assertThrows(
            BatchListenerFailedException.class,
            () -> listener.onMessage(List.of(line(0, "INC"), blank, line(2, " "))));
    assertEquals(List.of("INC"), handled);
    assertSame(blank, failed.getRecord());
    assertEquals(Optional.of(new InvalidLine(1, "blank")), ErrorResultException.errorOf(failed));
    assertTrue(
        failed
            .getMessage()
            .startsWith("The listener returned an error of type " + InvalidLine.class.getName()));
  }

  @Test
  void theBatchListenerNeedsAResult() {
    var listener = KafkaResults.<String, String>batchListener(record -> null);
    var noResult =
        assertThrows(NullPointerException.class, () -> listener.onMessage(List.of(line(0, "x"))));
    assertEquals("result", noResult.getMessage());
    assertThrows(NullPointerException.class, () -> KafkaResults.batchListener(null));
  }

  @Test
  void theErrorOfABatchSendsOnlyItsRecordToTheDeadLetterTopic() {
    var partition = new TopicPartition(TOPIC, 0);
    consumer.assign(List.of(partition));
    var records = List.of(line(0, "INC"), line(1, " "), line(2, "ALT"));
    var listener = KafkaResults.<String, String>batchListener(KafkaResultsTest::parse);
    var failed =
        assertThrows(BatchListenerFailedException.class, () -> listener.onMessage(records));
    var handler = KafkaResults.deadLetters(template);
    var batch = new ConsumerRecords<>(Map.of(partition, records), Map.of());
    var seek =
        assertThrows(
            KafkaException.class,
            () -> handler.handleBatch(failed, batch, consumer, container, () -> {}));
    assertSame(failed, seek.getCause());
    assertEquals(2L, consumer.position(partition));
    assertEquals(1, letters().size());
    var letter = letters().getFirst();
    assertEquals("movements-dlt", letter.topic());
    assertEquals(" ", letter.value());
    assertEquals(InvalidLine.class.getName(), header(letter, KafkaResults.ERROR_TYPE_HEADER));
  }

  @Test
  void rejectsMissingArguments() {
    assertThrows(NullPointerException.class, () -> KafkaResults.deadLetters(null));
    assertThrows(NullPointerException.class, () -> KafkaResults.deadLetters(template, null));
  }
}
