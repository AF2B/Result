package io.github.af2b.result.benchmarks;

import io.github.af2b.result.Result;
import io.vavr.control.Either;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * One validation written four ways: with {@link Result}, with the {@code Either} of Vavr, with an
 * exception and with {@link Optional}. The failing input breaks a rule of the domain, as most
 * expected failures do, so the cost measured is the one of reporting it. Run with "make bench".
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(1)
public class ComparisonBenchmark {

  private static final int MINIMUM = 0;
  private static final int FACTOR = 2;
  private static final String REJECTED = "must not be negative";

  // Fields, so that the compiler cannot fold the inputs into constants.
  private int valid = 21;
  private int invalid = -1;

  /** The error of the rule. */
  public record Negative(int value) {}

  /** The same error, reported by throwing. */
  public static final class NegativeException extends Exception {
    private static final long serialVersionUID = 1L;

    NegativeException() {
      super(REJECTED);
    }
  }

  private static Result<Integer, Negative> checkedResult(int value) {
    return Result.<Integer, Negative>ok(value)
        .filter(candidate -> candidate >= MINIMUM, Negative::new)
        .map(accepted -> accepted * FACTOR);
  }

  private static Either<Negative, Integer> checkedEither(int value) {
    return Either.<Negative, Integer>right(value)
        .filterOrElse(candidate -> candidate >= MINIMUM, Negative::new)
        .map(accepted -> accepted * FACTOR);
  }

  private static int checkedOrThrow(int value) throws NegativeException {
    if (value < MINIMUM) {
      throw new NegativeException();
    }
    return value * FACTOR;
  }

  private static int caught(int value) {
    try {
      return checkedOrThrow(value);
    } catch (NegativeException rejected) {
      return MINIMUM;
    }
  }

  private static Optional<Integer> checkedOptional(int value) {
    return Optional.of(value)
        .filter(candidate -> candidate >= MINIMUM)
        .map(accepted -> accepted * FACTOR);
  }

  /** Result, accepted input. */
  @Benchmark
  public Result<Integer, Negative> resultValid() {
    return checkedResult(valid);
  }

  /** Result, rejected input. */
  @Benchmark
  public Result<Integer, Negative> resultInvalid() {
    return checkedResult(invalid);
  }

  /** Vavr Either, accepted input. */
  @Benchmark
  public Either<Negative, Integer> eitherValid() {
    return checkedEither(valid);
  }

  /** Vavr Either, rejected input. */
  @Benchmark
  public Either<Negative, Integer> eitherInvalid() {
    return checkedEither(invalid);
  }

  /** Exception, accepted input. */
  @Benchmark
  public int exceptionValid() {
    return caught(valid);
  }

  /** Exception, rejected input: the stack trace is filled in, as by default. */
  @Benchmark
  public int exceptionInvalid() {
    return caught(invalid);
  }

  /** Optional, accepted input. */
  @Benchmark
  public Optional<Integer> optionalValid() {
    return checkedOptional(valid);
  }

  /** Optional, rejected input: fast, but the reason is lost. */
  @Benchmark
  public Optional<Integer> optionalInvalid() {
    return checkedOptional(invalid);
  }
}
