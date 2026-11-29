package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.errorprone.annotations.CanIgnoreReturnValue;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.NotSerializableException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ResultCasesTest {

  private static final int VALUE = 7;
  private static final String ERROR = "broken";

  private static final Result<Integer, String> SUCCESS = Result.ok(VALUE);
  private static final Result<Integer, String> FAILURE = Result.err(ERROR);

  // Like fail(), it stands in for a value of any type.
  @SuppressWarnings("TypeParameterUnusedInFormals")
  @CanIgnoreReturnValue
  private static <T> T never() {
    return fail("the function must not be called");
  }

  @Test
  void tellsTheCase() {
    assertTrue(SUCCESS.isOk());
    assertFalse(SUCCESS.isErr());
    assertFalse(FAILURE.isOk());
    assertTrue(FAILURE.isErr());
  }

  @Test
  void ifOkActsOnlyOnTheValue() {
    var seen = new ArrayList<Integer>();
    SUCCESS.ifOk(seen::add);
    FAILURE.ifOk(value -> never());
    assertEquals(List.of(VALUE), seen);
  }

  @Test
  void ifErrActsOnlyOnTheError() {
    var seen = new ArrayList<String>();
    FAILURE.ifErr(seen::add);
    SUCCESS.ifErr(error -> never());
    assertEquals(List.of(ERROR), seen);
  }

  @Test
  void ifOkOrElseActsOnTheHeldCase() {
    var seen = new ArrayList<String>();
    SUCCESS.ifOkOrElse(value -> seen.add("ok " + value), error -> never());
    FAILURE.ifOkOrElse(value -> never(), error -> seen.add("err " + error));
    assertEquals(List.of("ok " + VALUE, "err " + ERROR), seen);
  }

  @Test
  void actionsMustBeGiven() {
    assertThrows(NullPointerException.class, () -> SUCCESS.ifOk(null));
    assertThrows(NullPointerException.class, () -> FAILURE.ifErr(null));
    assertThrows(NullPointerException.class, () -> SUCCESS.ifOkOrElse(null, error -> {}));
    assertThrows(NullPointerException.class, () -> FAILURE.ifOkOrElse(value -> {}, null));
  }

  @Test
  void mapBothTransformsTheHeldCase() {
    assertEquals(Result.ok(VALUE * 2), SUCCESS.mapBoth(value -> value * 2, error -> never()));
    assertEquals(Result.err(ERROR.length()), FAILURE.mapBoth(value -> never(), String::length));
    assertThrows(NullPointerException.class, () -> SUCCESS.mapBoth(null, error -> 0));
    assertThrows(NullPointerException.class, () -> FAILURE.mapBoth(value -> 0, null));
    assertThrows(NullPointerException.class, () -> SUCCESS.mapBoth(value -> null, error -> 0));
  }

  @Test
  void swapExchangesTheSides() {
    assertEquals(Result.err(VALUE), SUCCESS.swap());
    assertEquals(Result.ok(ERROR), FAILURE.swap());
    assertEquals(SUCCESS, SUCCESS.swap().swap());
  }

  @Test
  void errorOptionalKeepsOnlyTheError() {
    assertEquals(Optional.of(ERROR), FAILURE.errorOptional());
    assertEquals(Optional.empty(), SUCCESS.errorOptional());
  }

  @Test
  void ofNullableTurnsNullIntoTheError() {
    assertEquals(SUCCESS, Result.ofNullable(VALUE, () -> never()));
    assertEquals(FAILURE, Result.<Integer, String>ofNullable(null, () -> ERROR));
    assertThrows(NullPointerException.class, () -> Result.ofNullable(VALUE, null));
    assertThrows(NullPointerException.class, () -> Result.ofNullable(null, () -> null));
  }

  @Test
  void flattenRemovesOneLevel() {
    Result<Result<Integer, String>, String> innerSuccess = Result.ok(SUCCESS);
    Result<Result<Integer, String>, String> innerFailure = Result.ok(FAILURE);
    Result<Result<Integer, String>, String> outerFailure = Result.err("outer");
    assertEquals(SUCCESS, Result.flatten(innerSuccess));
    assertEquals(FAILURE, Result.flatten(innerFailure));
    assertEquals(Result.err("outer"), Result.flatten(outerFailure));
  }

  @Test
  void survivesSerialization() throws IOException, ClassNotFoundException {
    assertEquals(SUCCESS, roundTrip(SUCCESS));
    assertEquals(FAILURE, roundTrip(FAILURE));
    var errors = new NonEmptyList<>(ERROR, List.of("second"));
    assertEquals(errors, roundTrip(errors));
    var split = Result.partition(List.of(SUCCESS, FAILURE));
    assertEquals(split, roundTrip(split));
  }

  @Test
  void serializationNeedsASerializableValue() {
    Result<Object, String> opaque = Result.ok(new Object());
    assertThrows(NotSerializableException.class, () -> roundTrip(opaque));
  }

  private static Object roundTrip(Object original) throws IOException, ClassNotFoundException {
    var bytes = new ByteArrayOutputStream();
    try (var output = new ObjectOutputStream(bytes)) {
      output.writeObject(original);
    }
    try (var input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
      return input.readObject();
    }
  }
}
