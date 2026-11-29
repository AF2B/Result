package io.github.af2b.result.vavr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.af2b.result.Result;
import io.vavr.control.Either;
import io.vavr.control.Try;
import io.vavr.control.Validation;
import org.junit.jupiter.api.Test;

class VavrResultsTest {

  private static final int VALUE = 42;
  private static final String ERROR = "broken";

  private static final Result<Integer, String> SUCCESS = Result.ok(VALUE);
  private static final Result<Integer, String> FAILURE = Result.err(ERROR);

  @Test
  void convertsAnEither() {
    assertEquals(SUCCESS, VavrResults.fromEither(Either.<String, Integer>right(VALUE)));
    assertEquals(FAILURE, VavrResults.fromEither(Either.<String, Integer>left(ERROR)));
    assertEquals(Either.right(VALUE), VavrResults.toEither(SUCCESS));
    assertEquals(Either.left(ERROR), VavrResults.toEither(FAILURE));
  }

  @Test
  void convertsATry() {
    var thrown = new IllegalStateException(ERROR);
    assertEquals(Result.ok(VALUE), VavrResults.fromTry(Try.success(VALUE)));
    assertSame(thrown, VavrResults.fromTry(Try.failure(thrown)).errorOptional().orElseThrow());
    assertEquals(Try.success(VALUE), VavrResults.toTry(Result.ok(VALUE)));
    assertSame(thrown, VavrResults.toTry(Result.err(thrown)).getCause());
  }

  @Test
  void convertsAValidation() {
    assertEquals(SUCCESS, VavrResults.fromValidation(Validation.<String, Integer>valid(VALUE)));
    assertEquals(FAILURE, VavrResults.fromValidation(Validation.<String, Integer>invalid(ERROR)));
    assertEquals(Validation.valid(VALUE), VavrResults.toValidation(SUCCESS));
    assertEquals(Validation.invalid(ERROR), VavrResults.toValidation(FAILURE));
  }

  @Test
  void rejectsNull() {
    assertThrows(NullPointerException.class, () -> VavrResults.fromEither(null));
    assertThrows(NullPointerException.class, () -> VavrResults.toEither(null));
    assertThrows(NullPointerException.class, () -> VavrResults.fromTry(null));
    assertThrows(NullPointerException.class, () -> VavrResults.toTry(null));
    assertThrows(NullPointerException.class, () -> VavrResults.fromValidation(null));
    assertThrows(NullPointerException.class, () -> VavrResults.toValidation(null));
    assertThrows(
        NullPointerException.class,
        () -> VavrResults.fromEither(Either.<String, Integer>right(null)));
    assertThrows(NullPointerException.class, () -> VavrResults.fromTry(Try.success(null)));
  }
}
