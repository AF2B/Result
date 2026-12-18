package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.errorprone.annotations.CanIgnoreReturnValue;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ResultTest {

  private static final int VALUE = 21;
  private static final int DOUBLED = 42;
  private static final String FAILURE = "failure";
  private static final String OTHER = "other";

  private static final Result<Integer, String> SUCCESS = Result.ok(VALUE);
  private static final Result<Integer, String> FAILED = Result.err(FAILURE);

  // Like fail(), it stands in for a value of any type.
  @SuppressWarnings("TypeParameterUnusedInFormals")
  @CanIgnoreReturnValue
  private static <T> T never() {
    return fail("the function must not be called");
  }

  @Test
  void rejectsNullValuesAndErrors() {
    assertThrows(NullPointerException.class, () -> Result.ok(null));
    assertThrows(NullPointerException.class, () -> Result.err(null));
    assertThrows(NullPointerException.class, () -> SUCCESS.map(value -> null));
    assertThrows(NullPointerException.class, () -> SUCCESS.flatMap(value -> null));
  }

  @Test
  void neverCapturesANullValueAsAnError() {
    assertThrows(NullPointerException.class, () -> Result.attempt(Exception.class, () -> null));
    assertThrows(
        NullPointerException.class, () -> Result.attempt(RuntimeException.class, () -> null));
  }

  @Test
  void representsSuccessWithoutAValue() {
    assertEquals(Result.ok(Unit.INSTANCE), Result.<String>ok());
  }

  @Test
  void runsAnActionThatProducesNothing() {
    var missing = new IOException(FAILURE);

    Result<Unit, IOException> failed =
        Result.attemptRun(
            IOException.class,
            () -> {
              throw missing;
            });

    assertEquals(Result.err(missing), failed);
    assertEquals(Result.ok(Unit.INSTANCE), Result.attemptRun(IOException.class, () -> {}));
  }

  @Test
  void rejectsAValueThatFailsTheCondition() {
    assertSame(SUCCESS, SUCCESS.filter(value -> value == VALUE, value -> never()));
    assertEquals(Result.err(OTHER), SUCCESS.filter(value -> value != VALUE, value -> OTHER));
    assertSame(FAILED, FAILED.filter(value -> never(), value -> never()));
  }

  @Test
  void observesOnlyTheMatchingCase() {
    var seen = new ArrayList<Object>();

    SUCCESS.peek(seen::add).peekError(error -> never());
    FAILED.peekError(seen::add).peek(value -> never());

    assertEquals(List.<Object>of(VALUE, FAILURE), seen);
  }

  @Test
  void widensTheErrorWithoutATypeWitness() {
    Result<Integer, CharSequence> widened =
        FAILED
            .mapErrorTo(CharSequence.class, error -> error)
            .flatMap(value -> Result.err(new StringBuilder(OTHER)));

    assertEquals(Result.err(FAILURE), widened);
    assertEquals(Result.ok(VALUE), SUCCESS.mapErrorTo(CharSequence.class, error -> never()));
    assertThrows(
        NullPointerException.class, () -> FAILED.mapErrorTo(CharSequence.class, error -> null));
  }

  @Test
  void switchesOverBothCasesWithoutADefault() {
    String described =
        switch (SUCCESS) {
          case Result.Ok<Integer, String>(var value) -> "got " + value;
          case Result.Err<Integer, String>(var error) -> "failed: " + error;
        };

    assertEquals("got " + VALUE, described);
  }

  @Test
  void mapsOnlyTheSuccess() {
    assertEquals(Result.ok(DOUBLED), SUCCESS.map(value -> value + value));
    assertEquals(FAILED, FAILED.map(value -> never()));
  }

  @Test
  void mapsOnlyTheError() {
    assertEquals(Result.err(FAILURE.length()), FAILED.mapError(String::length));
    assertEquals(Result.ok(VALUE), SUCCESS.mapError(error -> never()));
  }

  @Test
  void chainsUntilTheFirstError() {
    assertEquals(Result.ok(DOUBLED), SUCCESS.flatMap(value -> Result.ok(value + value)));
    assertEquals(FAILED, SUCCESS.flatMap(value -> FAILED));
    assertEquals(FAILED, FAILED.flatMap(value -> never()));
  }

  @Test
  void switchesToTheAlternativeAfterAFailure() {
    assertEquals(Result.err(OTHER), FAILED.orElse(error -> Result.err(OTHER)));
    assertEquals(Result.ok(VALUE), SUCCESS.orElse(error -> never()));
  }

  @Test
  void recoversFromAFailure() {
    assertEquals(Result.ok(FAILURE.length()), FAILED.recover(String::length));
    assertSame(SUCCESS, SUCCESS.recover(error -> never()));
  }

  @Test
  void recoversFromOneCaseOfTheError() {
    Result<Integer, Exception> missing = Result.err(new FileNotFoundException(FAILURE));
    Result<Integer, Exception> broken = Result.err(new IOException(FAILURE));
    Result<Integer, Exception> found = Result.ok(VALUE);
    assertEquals(
        Result.ok(FAILURE.length()),
        missing.recover(FileNotFoundException.class, error -> error.getMessage().length()));
    assertSame(broken, broken.recover(FileNotFoundException.class, error -> never()));
    assertSame(found, found.recover(FileNotFoundException.class, error -> never()));
    assertEquals(
        Result.ok(FAILURE.length()),
        broken.recover(IOException.class, error -> error.getMessage().length()));
    assertThrows(NullPointerException.class, () -> missing.recover(IOException.class, null));
    assertThrows(
        NullPointerException.class, () -> missing.recover((Class<IOException>) null, error -> 1));
    assertThrows(
        NullPointerException.class,
        () -> missing.recover(FileNotFoundException.class, error -> null));
  }

  @Test
  void foldsAndReadsBothCases() {
    assertEquals(VALUE, SUCCESS.<Integer>fold(value -> value, error -> never()));
    assertEquals(FAILURE, FAILED.fold(value -> never(), error -> error));
    assertEquals(VALUE, SUCCESS.getOrElse(error -> never()));
    assertEquals(FAILURE.length(), FAILED.getOrElse(String::length));
    assertEquals(Optional.of(VALUE), SUCCESS.toOptional());
    assertEquals(Optional.empty(), FAILED.toOptional());
  }

  @Test
  void turnsAbsenceIntoAnError() {
    assertEquals(SUCCESS, Result.fromOptional(Optional.of(VALUE), () -> never()));
    assertEquals(FAILED, Result.fromOptional(Optional.<Integer>empty(), () -> FAILURE));
  }

  @Test
  void capturesTheExpectedExceptionAndItsSubclasses() {
    var missing = new FileNotFoundException(FAILURE);

    Result<Integer, IOException> captured =
        Result.attempt(
            IOException.class,
            () -> {
              throw missing;
            });

    assertEquals(Result.err(missing), captured);
    assertEquals(Result.ok(VALUE), Result.attempt(IOException.class, () -> VALUE));
  }

  @Test
  void letsOtherExceptionsThrough() {
    var unexpected = new IllegalArgumentException(FAILURE);

    var thrown =
        assertThrows(
            IllegalArgumentException.class,
            () ->
                Result.attempt(
                    IOException.class,
                    () -> {
                      throw unexpected;
                    }));

    assertSame(unexpected, thrown);
  }

  @Test
  void keepsTheInterruptFlag() {
    var interruption = new InterruptedException(FAILURE);

    Result<Integer, InterruptedException> captured =
        Result.attempt(
            InterruptedException.class,
            () -> {
              throw interruption;
            });

    assertEquals(Result.err(interruption), captured);
    // Thread.interrupted also clears the flag for the following tests.
    assertTrue(Thread.interrupted());
  }

  @Test
  void collectsEveryValueInOrder() {
    var results = List.of(SUCCESS, Result.<Integer, String>ok(DOUBLED));

    assertEquals(Result.ok(List.of(VALUE, DOUBLED)), Result.sequence(results));
    assertEquals(Result.ok(List.of()), Result.sequence(List.<Result<Integer, String>>of()));
  }

  @Test
  void stopsAtTheFirstError() {
    var visited = new ArrayList<Integer>();

    Result<List<Integer>, String> outcome =
        Result.traverse(
            List.of(VALUE, DOUBLED, VALUE),
            item -> {
              visited.add(item);
              return item == DOUBLED ? Result.err(FAILURE) : Result.ok(item);
            });

    assertEquals(Result.err(FAILURE), outcome);
    assertEquals(List.of(VALUE, DOUBLED), visited);
  }

  @Test
  void returnsAnUnmodifiableList() {
    var values = Result.sequence(List.of(SUCCESS)).getOrElse(error -> never());

    assertThrows(UnsupportedOperationException.class, () -> values.add(DOUBLED));
  }

  @Test
  void streamsTheValueAndDropsTheError() {
    assertEquals(List.of(VALUE), SUCCESS.stream().toList());
    assertEquals(List.of(), FAILED.stream().toList());
    assertEquals(
        List.of(VALUE, VALUE),
        List.of(SUCCESS, FAILED, SUCCESS).stream().flatMap(Result::stream).toList());
  }
}
