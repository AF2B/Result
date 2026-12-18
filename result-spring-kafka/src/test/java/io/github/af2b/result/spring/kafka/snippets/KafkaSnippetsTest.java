package io.github.af2b.result.spring.kafka.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.af2b.result.Result;
import io.github.af2b.result.spring.kafka.ErrorResultException;
import io.github.af2b.result.spring.kafka.KafkaResults;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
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

  @Test
  void theExamplesBehaveAsDocumented() {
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
