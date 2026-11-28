package io.github.af2b.result.benchmarks;

import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/** Time and allocation of the common operations. Run with "make bench". */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class ResultBenchmark {

  private static final int SIZE = 100;
  private static final int FAILURE_EVERY = 10;
  private static final String FAILURE = "failure";

  private Result<Integer, String> success = Result.ok(1);
  private Result<Integer, String> failure = Result.err(FAILURE);
  private List<Result<Integer, String>> successes = List.of();
  private List<Result<Integer, String>> mixed = List.of();

  /** Builds the inputs once per trial. */
  @Setup
  public void prepare() {
    success = Result.ok(1);
    failure = Result.err(FAILURE);
    successes = IntStream.range(0, SIZE).mapToObj(Result::<Integer, String>ok).toList();
    mixed =
        IntStream.range(0, SIZE)
            .mapToObj(
                index ->
                    index % FAILURE_EVERY == 0
                        ? Result.<Integer, String>err(FAILURE)
                        : Result.<Integer, String>ok(index))
            .toList();
  }

  private static Result<Integer, String> increment(int value) {
    return Result.ok(value + 1);
  }

  private Stream<Result<Integer, String>> failingEarly() {
    return Stream.concat(Stream.of(failure), successes.stream());
  }

  /** A success is transformed: one new success. */
  @Benchmark
  public Result<Integer, String> mapSuccess() {
    return success.map(value -> value + 1);
  }

  /** A failure passes through map: no new object. */
  @Benchmark
  public Result<Integer, String> mapFailure() {
    return failure.map(value -> value + 1);
  }

  /** A failure passes through flatMap: no new object. */
  @Benchmark
  public Result<Integer, String> flatMapFailure() {
    return failure.flatMap(ResultBenchmark::increment);
  }

  /** Every result succeeds. */
  @Benchmark
  public Result<List<Integer>, String> sequenceSuccesses() {
    return Result.sequence(successes);
  }

  /** Every error is kept. */
  @Benchmark
  public Result<List<Integer>, NonEmptyList<String>> sequenceAllMixed() {
    return Result.sequenceAll(mixed);
  }

  /** The stream stops at its first element, which fails. */
  @Benchmark
  public Result<List<Integer>, String> sequenceStreamFailingEarly() {
    return Result.sequence(failingEarly());
  }

  /** The collector reads the whole stream although the first element fails. */
  @Benchmark
  public Result<List<Integer>, String> collectStreamFailingEarly() {
    return failingEarly().collect(Result.toResultList());
  }
}
