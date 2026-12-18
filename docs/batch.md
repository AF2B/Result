# Spring Batch

`result-spring-batch` lets a Spring Batch step process its items into a `Result`. An item whose result is an error is skipped, a listener receives it with its error, and the step fails once too many items are skipped.

```xml
<dependency>
  <groupId>io.github.af2b</groupId>
  <artifactId>result-spring-batch</artifactId>
  <version>9</version>
</dependency>
```

## Process a file line by line

A movement file brings one line per member. Parsing a line gives the movement, or the reason why the line is invalid:

```java
import io.github.af2b.result.spring.batch.BatchResults;
import io.github.af2b.result.spring.batch.ErrorResultException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ItemReader;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.transaction.PlatformTransactionManager;

record Movement(String member, String plan) {}

sealed interface InvalidLine {}
record MissingMember() implements InvalidLine {}
record UnknownPlan(String plan) implements InvalidLine {}

static Result<Movement, InvalidLine> parse(String line) {
  var fields = line.split(";", -1);
  if (fields.length < 2 || fields[0].isBlank()) {
    return Result.err(new MissingMember());
  }
  return "BASIC".equals(fields[1]) || "GOLD".equals(fields[1])
      ? Result.ok(new Movement(fields[0], fields[1]))
      : Result.err(new UnknownPlan(fields[1]));
}
```

`BatchResults.processor` turns the parser into an `ItemProcessor`. A fault-tolerant step skips the items whose result is an error, and `BatchResults.onError` hands each of them to a listener, here a list of rejected lines:

```java
static final int CHUNK = 100;
static final long MOST_INVALID_LINES = 50;

record Rejected(String line, InvalidLine error) {}

static Step movements(
    JobRepository repository,
    PlatformTransactionManager transactions,
    ItemReader<String> lines,
    ItemWriter<Movement> movements,
    List<Rejected> rejected) {
  return new StepBuilder("movements", repository)
      .<String, Movement>chunk(CHUNK)
      .transactionManager(transactions)
      .reader(lines)
      .processor(BatchResults.processor(line -> parse(line)))
      .writer(movements)
      .faultTolerant()
      .skip(ErrorResultException.class)
      .skipLimit(MOST_INVALID_LINES)
      .skipListener(
          BatchResults.onError(
              InvalidLine.class, (line, error) -> rejected.add(new Rejected(line, error))))
      .build();
}
```

| The processor returns | The step |
|---|---|
| a success | writes the value |
| an error | skips the line, counts it in the process skip count and hands it to the listener |
| more errors than the skip limit | fails, so a file with too many invalid lines stops before it is half applied |

The listener runs in the transaction of the chunk: a file of rejected lines written there matches what the step applied. An exception that the listener throws fails the step, and so does an error of another class than the one it expects.

## What the step does not skip

Only `ErrorResultException` is skipped: an exception of the processor, such as a lost connection, fails the step as before, or follows the `retry` and `skip` rules you add for it. The listener receives only the items skipped for an error; give the step other skip listeners for the rest.

A parser that adds a context to its errors with `context` still reaches `onError(InvalidLine.class, ...)`: the listener receives the error inside the context. Pass `ErrorContext.class` to receive the context with its trail.

The exception has no stack trace, and its message names the type of the error only. An error is an expected outcome, and its fields may hold personal data that should not reach the logs of the job.

## Another listener

`ErrorResultException.errorOf(exception)` gives the error of an item from the exception that a listener of your own receives, such as `onSkipInProcess` of a `SkipListener` that also handles other skips.
