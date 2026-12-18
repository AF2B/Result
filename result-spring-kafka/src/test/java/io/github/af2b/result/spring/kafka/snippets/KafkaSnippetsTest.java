package io.github.af2b.result.spring.kafka.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.af2b.result.Result;
import io.github.af2b.result.spring.kafka.ErrorResultException;
import io.github.af2b.result.spring.kafka.KafkaResults;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.BatchListenerFailedException;
import org.springframework.kafka.listener.BatchMessageListener;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.mock.MockProducerFactory;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class KafkaSnippetsTest {

  record Movement(String member) {}

  record InvalidMovement(String reason) {}

  static Result<Movement, InvalidMovement> parse(String line) {
    return line.isBlank()
        ? Result.err(new InvalidMovement("blank line"))
        : Result.ok(new Movement(line));
  }

  static final java.util.List<Movement> APPLIED = new java.util.ArrayList<>();

  static void apply(Movement movement) {
    APPLIED.add(movement);
  }

  // @start region="listener"
  static class Movements {
    @KafkaListener(topics = "movements")
    void on(String line) {
      apply(KafkaResults.requireOk(parse(line)));
    }

    @Bean
    DefaultErrorHandler errorHandler(KafkaOperations<Object, Object> template) {
      return KafkaResults.deadLetters(template);
    }
  }

  // @end

  static BatchMessageListener<String, String> movementBatches() {
    // @start region="batchListener"
    BatchMessageListener<String, String> batches =
        KafkaResults.batchListener(
            record -> parse(record.value()).peek(movement -> apply(movement)));
    // @end
    return batches;
  }

  @Test
  void theBatchExampleStopsAtTheFirstError() {
    APPLIED.clear();
    var blank = new ConsumerRecord<>("movements", 0, 1L, "M-002", " ");
    var failed =
        assertThrows(
            BatchListenerFailedException.class,
            () ->
                movementBatches()
                    .onMessage(
                        java.util.List.of(
                            new ConsumerRecord<>("movements", 0, 0L, "M-001", "M-001"),
                            blank,
                            new ConsumerRecord<>("movements", 0, 2L, "M-003", "M-003"))));
    assertEquals(java.util.List.of(new Movement("M-001")), APPLIED);
    assertEquals(blank, failed.getRecord());
  }

  @Test
  void theExamplesBehaveAsDocumented() {
    APPLIED.clear();
    var movements = new Movements();
    movements.on("M-001");
    assertEquals(java.util.List.of(new Movement("M-001")), APPLIED);
    assertThrows(ErrorResultException.class, () -> movements.on(" "));
    var handler =
        movements.errorHandler(
            new KafkaTemplate<>(
                new MockProducerFactory<>(org.apache.kafka.clients.producer.MockProducer::new)));
    assertEquals(DefaultErrorHandler.class, handler.getClass());
  }
}
