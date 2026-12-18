package io.github.af2b.result.spring.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.configuration.support.MapJobRegistry;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.launch.support.TaskExecutorJobOperator;
import org.springframework.batch.core.listener.SkipListener;
import org.springframework.batch.core.repository.support.ResourcelessJobRepository;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.support.ListItemReader;
import org.springframework.batch.infrastructure.item.support.ListItemWriter;
import org.springframework.batch.infrastructure.support.transaction.ResourcelessTransactionManager;

class BatchResultsTest {

  private static final int CHUNK = 2;

  record Movement(String member, String plan) {}

  sealed interface InvalidLine {
    record MissingMember() implements InvalidLine {}

    record UnknownPlan(String plan) implements InvalidLine {}
  }

  static Result<Movement, InvalidLine> parse(String line) {
    var fields = line.split(";", -1);
    if (fields[0].isBlank()) {
      return Result.err(new InvalidLine.MissingMember());
    }
    return "BASIC".equals(fields[1])
        ? Result.ok(new Movement(fields[0], fields[1]))
        : Result.err(new InvalidLine.UnknownPlan(fields[1]));
  }

  private final ResourcelessJobRepository repository = new ResourcelessJobRepository();
  private final ListItemWriter<Movement> writer = new ListItemWriter<>();
  private final Map<String, InvalidLine> rejected = new java.util.LinkedHashMap<>();

  private JobExecution run(
      List<String> lines, long skipLimit, SkipListener<String, Movement> listener)
      throws Exception {
    return run(lines, skipLimit, listener, BatchResultsTest::parse);
  }

  private JobExecution run(
      List<String> lines,
      long skipLimit,
      SkipListener<String, Movement> listener,
      Function<String, ? extends Result<Movement, ?>> parser)
      throws Exception {
    var step =
        new StepBuilder("movements", repository)
            .<String, Movement>chunk(CHUNK)
            .transactionManager(new ResourcelessTransactionManager())
            .reader(new ListItemReader<>(lines))
            .processor(BatchResults.<String, Movement>processor(parser))
            .writer(writer)
            .faultTolerant()
            .skip(ErrorResultException.class)
            .skipLimit(skipLimit)
            .skipListener(listener)
            .build();
    var job = new JobBuilder("movement-file", repository).start(step).build();
    var operator = new TaskExecutorJobOperator();
    operator.setJobRepository(repository);
    operator.setJobRegistry(new MapJobRegistry());
    operator.afterPropertiesSet();
    return operator.start(job, new JobParameters());
  }

  private SkipListener<String, Movement> collecting() {
    return BatchResults.onError(InvalidLine.class, rejected::put);
  }

  private static StepExecution step(JobExecution execution) {
    return execution.getStepExecutions().iterator().next();
  }

  @Test
  void skipsTheItemsWhoseResultIsAnError() throws Exception {
    var execution =
        run(
            List.of("M-001;BASIC", ";BASIC", "M-002;BASIC", "M-003;GOLD", "M-004;BASIC"),
            10,
            collecting());
    assertEquals(BatchStatus.COMPLETED, execution.getStatus());
    assertEquals(
        List.of(
            new Movement("M-001", "BASIC"),
            new Movement("M-002", "BASIC"),
            new Movement("M-004", "BASIC")),
        writer.getWrittenItems());
    assertEquals(
        Map.of(
            ";BASIC", new InvalidLine.MissingMember(),
            "M-003;GOLD", new InvalidLine.UnknownPlan("GOLD")),
        rejected);
    assertEquals(2, step(execution).getProcessSkipCount());
    assertEquals(3, step(execution).getWriteCount());
  }

  private static Result<Movement, ErrorContext<InvalidLine>> parseInContext(String line) {
    return parse(line).context("reading the movement file");
  }

  @Test
  void matchesAnErrorWithAContextByTheErrorInsideIt() throws Exception {
    var execution =
        run(
            List.of("M-001;BASIC", "M-003;GOLD"),
            10,
            collecting(),
            BatchResultsTest::parseInContext);
    assertEquals(BatchStatus.COMPLETED, execution.getStatus());
    assertEquals(Map.of("M-003;GOLD", new InvalidLine.UnknownPlan("GOLD")), rejected);
  }

  @Test
  void handsTheContextToAListenerOfContexts() throws Exception {
    var contexts = new ArrayList<ErrorContext<?>>();
    var execution =
        run(
            List.of("M-003;GOLD"),
            10,
            BatchResults.onError(ErrorContext.class, (line, error) -> contexts.add(error)),
            BatchResultsTest::parseInContext);
    assertEquals(BatchStatus.COMPLETED, execution.getStatus());
    assertEquals(List.of("reading the movement file"), contexts.getFirst().trail().toList());
  }

  @Test
  void failsPastTheSkipLimit() throws Exception {
    var execution = run(List.of(";BASIC", "M-001;GOLD", "M-002;GOLD"), 1, collecting());
    assertEquals(BatchStatus.FAILED, execution.getStatus());
  }

  @Test
  void anErrorOfAnotherTypeFailsTheStep() throws Exception {
    var execution =
        run(List.of("M-001;GOLD"), 10, BatchResults.onError(String.class, (line, error) -> {}));
    assertEquals(BatchStatus.FAILED, execution.getStatus());
    var failure =
        execution.getAllFailureExceptions().stream()
            .flatMap(BatchResultsTest::causes)
            .filter(IllegalStateException.class::isInstance)
            .findFirst()
            .orElseThrow();
    assertEquals(
        "The processor returned an error of type "
            + InvalidLine.UnknownPlan.class.getName()
            + ", not java.lang.String",
        failure.getMessage());
  }

  private static java.util.stream.Stream<Throwable> causes(Throwable exception) {
    return java.util.stream.Stream.iterate(exception, cause -> cause != null, Throwable::getCause);
  }

  @Test
  void theProcessorGivesTheValueOrThrowsTheError() throws Exception {
    var processor = BatchResults.<String, Movement>processor(BatchResultsTest::parse);
    assertEquals(new Movement("M-001", "BASIC"), processor.process("M-001;BASIC"));
    var thrown = assertThrows(ErrorResultException.class, () -> processor.process("M-001;GOLD"));
    assertEquals(new InvalidLine.UnknownPlan("GOLD"), thrown.error());
    assertEquals(
        "The processor returned an error of type " + InvalidLine.UnknownPlan.class.getName(),
        thrown.getMessage());
    assertEquals(0, thrown.getStackTrace().length);
    assertNull(thrown.getCause());
  }

  @Test
  void theProcessorNeedsAResult() {
    var processor = BatchResults.<String, Movement>processor(line -> null);
    var thrown = assertThrows(NullPointerException.class, () -> processor.process("M-001;BASIC"));
    assertEquals("result", thrown.getMessage());
  }

  @Test
  void theListenerReceivesOnlyTheErrorsOfTheProcessor() {
    var received = new ArrayList<String>();
    var listener =
        BatchResults.<String, Movement, InvalidLine>onError(
            InvalidLine.class, (line, error) -> received.add(line + " " + error));
    listener.onSkipInProcess("a", new ErrorResultException(new InvalidLine.MissingMember()));
    listener.onSkipInProcess("b", new IOException("disk"));
    listener.onSkipInRead(new ErrorResultException(new InvalidLine.MissingMember()));
    listener.onSkipInWrite(
        new Movement("M-009", "BASIC"), new ErrorResultException(new InvalidLine.MissingMember()));
    assertEquals(List.of("a MissingMember[]"), received);
  }

  @Test
  void aFailingListenerFailsTheStep() {
    var unchecked =
        BatchResults.<String, Movement, InvalidLine>onError(
            InvalidLine.class,
            (line, error) -> {
              throw new IllegalArgumentException("full");
            });
    var error = new ErrorResultException(new InvalidLine.MissingMember());
    var thrown =
        assertThrows(IllegalArgumentException.class, () -> unchecked.onSkipInProcess("a", error));
    assertEquals("full", thrown.getMessage());
    var checked =
        BatchResults.<String, Movement, InvalidLine>onError(
            InvalidLine.class,
            (line, invalid) -> {
              throw new IOException("disk");
            });
    var wrapped =
        assertThrows(IllegalStateException.class, () -> checked.onSkipInProcess("a", error));
    assertEquals("The error listener failed", wrapped.getMessage());
    assertInstanceOf(IOException.class, wrapped.getCause());
    assertFalse(Thread.currentThread().isInterrupted());
  }

  @Test
  void anInterruptedListenerKeepsTheThreadInterrupted() {
    var interrupted =
        BatchResults.<String, Movement, InvalidLine>onError(
            InvalidLine.class,
            (line, error) -> {
              throw new InterruptedException("stopping");
            });
    var error = new ErrorResultException(new InvalidLine.MissingMember());
    try {
      var wrapped =
          assertThrows(IllegalStateException.class, () -> interrupted.onSkipInProcess("a", error));
      assertInstanceOf(InterruptedException.class, wrapped.getCause());
      assertTrue(Thread.currentThread().isInterrupted());
    } finally {
      Thread.interrupted();
    }
  }

  @Test
  void errorOfFindsTheErrorAmongTheCauses() {
    var error = new InvalidLine.MissingMember();
    var exception = new ErrorResultException(error);
    assertEquals(Optional.of(error), ErrorResultException.errorOf(exception));
    assertEquals(
        Optional.of(error), ErrorResultException.errorOf(new RuntimeException("wrap", exception)));
    assertEquals(Optional.empty(), ErrorResultException.errorOf(new IOException("disk")));
    assertEquals(Optional.empty(), ErrorResultException.errorOf(null));
    assertSame(error, exception.error());
  }

  @Test
  void rejectsMissingArguments() {
    assertThrows(NullPointerException.class, () -> BatchResults.processor(null));
    assertThrows(NullPointerException.class, () -> BatchResults.onError(null, (item, error) -> {}));
    assertThrows(NullPointerException.class, () -> BatchResults.onError(String.class, null));
    var thrown = assertThrows(NullPointerException.class, () -> new ErrorResultException(null));
    assertEquals("error", thrown.getMessage());
  }
}
