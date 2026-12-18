package io.github.af2b.result.spring.batch.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.spring.batch.BatchResults;
import io.github.af2b.result.spring.batch.ErrorResultException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.repository.support.ResourcelessJobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.support.ListItemReader;
import org.springframework.batch.infrastructure.item.support.ListItemWriter;
import org.springframework.batch.infrastructure.support.transaction.ResourcelessTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class BatchSnippetsTest {

  record Movement(String member) {}

  record InvalidLine(String reason) {}

  static Result<Movement, InvalidLine> parse(String line) {
    return line.isBlank() ? Result.err(new InvalidLine("blank")) : Result.ok(new Movement(line));
  }

  final List<String> rejected = new ArrayList<>();

  // @start region="step"
  Step movements(JobRepository repository, PlatformTransactionManager transactions) {
    return new StepBuilder("movements", repository)
        .<String, Movement>chunk(100)
        .transactionManager(transactions)
        .reader(new ListItemReader<>(List.of("M-001", " ")))
        .processor(BatchResults.processor(line -> parse(line)))
        .writer(new ListItemWriter<>())
        .faultTolerant()
        .skip(ErrorResultException.class)
        .skipLimit(50)
        .skipListener(
            BatchResults.onError(InvalidLine.class, (line, error) -> rejected.add(error.reason())))
        .build();
  }

  // @end

  @Test
  void theExamplesBehaveAsDocumented() {
    var step = movements(new ResourcelessJobRepository(), new ResourcelessTransactionManager());
    assertEquals("movements", step.getName());
  }
}
