# Kafka

`result-spring-kafka` lets a Spring for Apache Kafka listener return its errors as a `Result`. A record whose listener returns an error goes to a dead-letter topic at once, with the type of the error in a header. A record whose listener throws is retried first, as before.

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result-spring-kafka</artifactId>
  <version>9</version>
</dependency>
```

## Return the error of a record

A movement file arrives line by line on a topic. Parsing a line gives the movement, or the reason why the line is invalid:

```java
import io.github.af2b.result.spring.kafka.ErrorResultException;
import io.github.af2b.result.spring.kafka.KafkaResults;
import java.nio.charset.StandardCharsets;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.BatchMessageListener;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.MessageListener;

record Movement(String member, String plan) {}

sealed interface InvalidLine {}
record MissingField(String field) implements InvalidLine {}
record UnknownPlan(String plan) implements InvalidLine {}

static Result<Movement, InvalidLine> parse(String line) {
  var fields = line.split(";", -1);
  if (fields.length < 2 || fields[0].isBlank()) {
    return Result.err(new MissingField("member"));
  }
  return "BASIC".equals(fields[1]) || "GOLD".equals(fields[1])
      ? Result.ok(new Movement(fields[0], fields[1]))
      : Result.err(new UnknownPlan(fields[1]));
}

static void apply(Movement movement) {}
```

`KafkaResults.requireOk` gives the value of a success, and throws an `ErrorResultException` for an error, which the container hands to its error handler:

```java
@KafkaListener(topics = "movements")
void onMovement(String line) {
  apply(KafkaResults.requireOk(parse(line)));
}
```

## Send the errors to a dead-letter topic

Declare the error handler as a bean; Spring Boot gives it to the listener containers:

```java
@Bean
DefaultErrorHandler errorHandler(KafkaOperations<Object, Object> template) {
  return KafkaResults.deadLetters(template);
}
```

| The listener | The record |
|---|---|
| returns normally | is done |
| returns an error | goes to `movements-dlt` at once: reading it again gives the same error |
| throws an exception | is read again, up to 10 times in all, then goes to `movements-dlt` |

A dead letter keeps the key, the value and the headers of the record. The headers that Spring adds say where it came from. The `result_error_type` header (`KafkaResults.ERROR_TYPE_HEADER`) holds the full class name of the error, as `Class.getName` gives it, such as `com.example.movements.UnknownPlan`; for an error wrapped by `context`, the class name of the error it wraps, so a consumer of the dead letters can sort them without parsing the value.

The `ErrorResultException` has no stack trace, and its message names the type of the error only. An error is an expected outcome, and its fields may hold personal data that should not reach the logs or the headers.

## Describe the error

To help the people who read the dead letters, give a description of each error. It goes in the `result_error` header (`KafkaResults.ERROR_HEADER`):

```java
static String describe(Object error) {
  return switch (error) {
    case MissingField(var field) -> "missing " + field;
    case UnknownPlan(var plan) -> "unknown plan " + plan;
    default -> null;
  };
}

@Bean
DefaultErrorHandler describedErrorHandler(KafkaOperations<Object, Object> template) {
  return KafkaResults.deadLetters(template, error -> describe(error));
}
```

Leave out of the description anything personal that the error holds, such as a name or a document number: the header is read by whoever reads the topic.

## Without an annotation

`KafkaResults.listener` turns a function from a record to a result into a `MessageListener`, for a container built by hand:

```java
static MessageListener<String, String> movements() {
  return KafkaResults.listener((ConsumerRecord<String, String> record) -> parse(record.value()));
}
```

An error handler of your own finds the error of a failed record with `ErrorResultException.errorOf(exception)`, which looks through the exceptions that wrap it.

## Batches

A listener of batches gets many records at once. `KafkaResults.batchListener` handles them in order and stops at the first error, naming its record to the error handler:

```java
static BatchMessageListener<String, String> movementBatches() {
  return KafkaResults.batchListener(
      (ConsumerRecord<String, String> record) -> parse(record.value()).peek(movement -> apply(movement)));
}
```

With the handler of `deadLetters`, the records before the error are committed, the record of the error goes to `movements-dlt` at once, and the records after it are read again. A batch whose third line has an unknown plan applies the first two lines, sends the third to the dead letters, and starts the next batch at the fourth.

## Retry an error

The handler that `deadLetters` returns is a `DefaultErrorHandler`: change it as usual. To retry the errors like exceptions, such as a reference table that may not be loaded yet, remove the classification of `ErrorResultException`:

```java
@Bean
DefaultErrorHandler retryingErrorHandler(KafkaOperations<Object, Object> template) {
  var handler = KafkaResults.deadLetters(template);
  handler.removeClassification(ErrorResultException.class);
  return handler;
}
```
