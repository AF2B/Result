package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.errorprone.annotations.CanIgnoreReturnValue;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResultZipTest {

  private static final Result<Integer, String> ONE = Result.ok(1);
  private static final Result<Integer, String> TWO = Result.ok(2);
  private static final Result<Integer, String> THREE = Result.ok(3);
  private static final Result<Integer, String> FOUR = Result.ok(4);
  private static final Result<Integer, String> FIVE = Result.ok(5);
  private static final Result<Integer, String> SIX = Result.ok(6);
  private static final Result<Integer, String> SEVEN = Result.ok(7);
  private static final Result<Integer, String> EIGHT = Result.ok(8);

  // Like fail(), it stands in for a value of any type.
  @SuppressWarnings("TypeParameterUnusedInFormals")
  @CanIgnoreReturnValue
  private static <T> T never() {
    return fail("the function must not be called");
  }

  private static Result<Integer, String> error(int position) {
    return Result.err("e" + position);
  }

  // Successes before the position, then an error at every position from it: the first one wins.
  private static List<Result<Integer, String>> withErrorsFrom(int position, int count) {
    var results = new ArrayList<Result<Integer, String>>(count);
    for (var index = 1; index <= count; index++) {
      results.add(index < position ? Result.ok(index) : error(index));
    }
    return results;
  }

  @Test
  void zipThreeGivesTheValuesInOrderOrTheFirstError() {
    assertEquals(Result.ok(123), Result.zip(ONE, TWO, THREE, (a, b, c) -> (a * 10 + b) * 10 + c));
    for (var position = 1; position <= 3; position++) {
      var results = withErrorsFrom(position, 3);
      assertEquals(
          error(position),
          Result.zip(results.get(0), results.get(1), results.get(2), (a, b, c) -> never()));
    }
    assertThrows(NullPointerException.class, () -> Result.zip(ONE, TWO, THREE, null));
    assertThrows(NullPointerException.class, () -> Result.zip(error(1), TWO, null, (a, b, c) -> 0));
    assertThrows(NullPointerException.class, () -> Result.zip(ONE, TWO, THREE, (a, b, c) -> null));
  }

  @Test
  void zipFourGivesTheValuesInOrderOrTheFirstError() {
    assertEquals(
        Result.ok(1234),
        Result.zip(ONE, TWO, THREE, FOUR, (a, b, c, d) -> ((a * 10 + b) * 10 + c) * 10 + d));
    for (var position = 1; position <= 4; position++) {
      var results = withErrorsFrom(position, 4);
      assertEquals(
          error(position),
          Result.zip(
              results.get(0),
              results.get(1),
              results.get(2),
              results.get(3),
              (a, b, c, d) -> never()));
    }
    assertThrows(NullPointerException.class, () -> Result.zip(ONE, TWO, THREE, FOUR, null));
    assertThrows(
        NullPointerException.class,
        () -> Result.zip(error(1), TWO, THREE, null, (a, b, c, d) -> 0));
    assertThrows(
        NullPointerException.class, () -> Result.zip(ONE, TWO, THREE, FOUR, (a, b, c, d) -> null));
  }

  @Test
  void zipFiveGivesTheValuesInOrderOrTheFirstError() {
    assertEquals(
        Result.ok(12345),
        Result.zip(
            ONE,
            TWO,
            THREE,
            FOUR,
            FIVE,
            (a, b, c, d, e) -> (((a * 10 + b) * 10 + c) * 10 + d) * 10 + e));
    for (var position = 1; position <= 5; position++) {
      var results = withErrorsFrom(position, 5);
      assertEquals(
          error(position),
          Result.zip(
              results.get(0),
              results.get(1),
              results.get(2),
              results.get(3),
              results.get(4),
              (a, b, c, d, e) -> never()));
    }
    assertThrows(NullPointerException.class, () -> Result.zip(ONE, TWO, THREE, FOUR, FIVE, null));
    assertThrows(
        NullPointerException.class,
        () -> Result.zip(error(1), TWO, THREE, FOUR, null, (a, b, c, d, e) -> 0));
    assertThrows(
        NullPointerException.class,
        () -> Result.zip(ONE, TWO, THREE, FOUR, FIVE, (a, b, c, d, e) -> null));
  }

  @Test
  void zipSixGivesTheValuesInOrderOrTheFirstError() {
    assertEquals(
        Result.ok(123456),
        Result.zip(
            ONE,
            TWO,
            THREE,
            FOUR,
            FIVE,
            SIX,
            (a, b, c, d, e, f) -> ((((a * 10 + b) * 10 + c) * 10 + d) * 10 + e) * 10 + f));
    for (var position = 1; position <= 6; position++) {
      var results = withErrorsFrom(position, 6);
      assertEquals(
          error(position),
          Result.zip(
              results.get(0),
              results.get(1),
              results.get(2),
              results.get(3),
              results.get(4),
              results.get(5),
              (a, b, c, d, e, f) -> never()));
    }
    assertThrows(
        NullPointerException.class, () -> Result.zip(ONE, TWO, THREE, FOUR, FIVE, SIX, null));
    assertThrows(
        NullPointerException.class,
        () -> Result.zip(error(1), TWO, THREE, FOUR, FIVE, null, (a, b, c, d, e, f) -> 0));
    assertThrows(
        NullPointerException.class,
        () -> Result.zip(ONE, TWO, THREE, FOUR, FIVE, SIX, (a, b, c, d, e, f) -> null));
  }

  @Test
  void zipSevenGivesTheValuesInOrderOrTheFirstError() {
    assertEquals(
        Result.ok(1234567),
        Result.zip(
            ONE,
            TWO,
            THREE,
            FOUR,
            FIVE,
            SIX,
            SEVEN,
            (a, b, c, d, e, f, g) ->
                (((((a * 10 + b) * 10 + c) * 10 + d) * 10 + e) * 10 + f) * 10 + g));
    for (var position = 1; position <= 7; position++) {
      var results = withErrorsFrom(position, 7);
      assertEquals(
          error(position),
          Result.zip(
              results.get(0),
              results.get(1),
              results.get(2),
              results.get(3),
              results.get(4),
              results.get(5),
              results.get(6),
              (a, b, c, d, e, f, g) -> never()));
    }
    assertThrows(
        NullPointerException.class,
        () -> Result.zip(ONE, TWO, THREE, FOUR, FIVE, SIX, SEVEN, null));
    assertThrows(
        NullPointerException.class,
        () -> Result.zip(error(1), TWO, THREE, FOUR, FIVE, SIX, null, (a, b, c, d, e, f, g) -> 0));
    assertThrows(
        NullPointerException.class,
        () -> Result.zip(ONE, TWO, THREE, FOUR, FIVE, SIX, SEVEN, (a, b, c, d, e, f, g) -> null));
  }

  @Test
  void zipEightGivesTheValuesInOrderOrTheFirstError() {
    assertEquals(
        Result.ok(12345678),
        Result.zip(
            ONE,
            TWO,
            THREE,
            FOUR,
            FIVE,
            SIX,
            SEVEN,
            EIGHT,
            (a, b, c, d, e, f, g, h) ->
                ((((((a * 10 + b) * 10 + c) * 10 + d) * 10 + e) * 10 + f) * 10 + g) * 10 + h));
    for (var position = 1; position <= 8; position++) {
      var results = withErrorsFrom(position, 8);
      assertEquals(
          error(position),
          Result.zip(
              results.get(0),
              results.get(1),
              results.get(2),
              results.get(3),
              results.get(4),
              results.get(5),
              results.get(6),
              results.get(7),
              (a, b, c, d, e, f, g, h) -> never()));
    }
    assertThrows(
        NullPointerException.class,
        () -> Result.zip(ONE, TWO, THREE, FOUR, FIVE, SIX, SEVEN, EIGHT, null));
    assertThrows(
        NullPointerException.class,
        () ->
            Result.zip(
                error(1), TWO, THREE, FOUR, FIVE, SIX, SEVEN, null, (a, b, c, d, e, f, g, h) -> 0));
    assertThrows(
        NullPointerException.class,
        () ->
            Result.zip(
                ONE, TWO, THREE, FOUR, FIVE, SIX, SEVEN, EIGHT, (a, b, c, d, e, f, g, h) -> null));
  }
}
