package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.errorprone.annotations.CanIgnoreReturnValue;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResultWideZipTest {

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

  private static Result<Integer, NonEmptyList<String>> errors(String first, String... others) {
    return Result.err(new NonEmptyList<>(first, List.of(others)));
  }

  // Each argument lands in its own place: a digit per position.
  @Test
  void sixValuesReachTheCombinerInOrder() {
    assertEquals(
        Result.ok(123456),
        Result.zipAll(
            ONE,
            TWO,
            THREE,
            FOUR,
            FIVE,
            SIX,
            (a, b, c, d, e, f) -> ((((a * 10 + b) * 10 + c) * 10 + d) * 10 + e) * 10 + f));
  }

  @Test
  void sevenValuesReachTheCombinerInOrder() {
    assertEquals(
        Result.ok(1234567),
        Result.zipAll(
            ONE,
            TWO,
            THREE,
            FOUR,
            FIVE,
            SIX,
            SEVEN,
            (a, b, c, d, e, f, g) ->
                (((((a * 10 + b) * 10 + c) * 10 + d) * 10 + e) * 10 + f) * 10 + g));
  }

  @Test
  void eightValuesReachTheCombinerInOrder() {
    assertEquals(
        Result.ok(12345678),
        Result.zipAll(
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
  }

  @Test
  void everyErrorIsKeptInArgumentOrder() {
    assertEquals(
        errors("e1", "e2", "e3", "e4", "e5", "e6"),
        Result.zipAll(
            error(1),
            error(2),
            error(3),
            error(4),
            error(5),
            error(6),
            (a, b, c, d, e, f) -> never()));
    assertEquals(
        errors("e1", "e2", "e3", "e4", "e5", "e6", "e7"),
        Result.zipAll(
            error(1),
            error(2),
            error(3),
            error(4),
            error(5),
            error(6),
            error(7),
            (a, b, c, d, e, f, g) -> never()));
    assertEquals(
        errors("e1", "e2", "e3", "e4", "e5", "e6", "e7", "e8"),
        Result.zipAll(
            error(1),
            error(2),
            error(3),
            error(4),
            error(5),
            error(6),
            error(7),
            error(8),
            (a, b, c, d, e, f, g, h) -> never()));
  }

  @Test
  void aSingleErrorIsReported() {
    assertEquals(
        errors("e6"),
        Result.zipAll(ONE, TWO, THREE, FOUR, FIVE, error(6), (a, b, c, d, e, f) -> never()));
    assertEquals(
        errors("e7"),
        Result.zipAll(
            ONE, TWO, THREE, FOUR, FIVE, SIX, error(7), (a, b, c, d, e, f, g) -> never()));
    assertEquals(
        errors("e8"),
        Result.zipAll(
            ONE,
            TWO,
            THREE,
            FOUR,
            FIVE,
            SIX,
            SEVEN,
            error(8),
            (a, b, c, d, e, f, g, h) -> never()));
  }

  @Test
  void theCombinerMustBeGiven() {
    assertThrows(
        NullPointerException.class,
        () ->
            Result.zipAll(
                ONE,
                TWO,
                THREE,
                FOUR,
                FIVE,
                SIX,
                (Function6<Integer, Integer, Integer, Integer, Integer, Integer, Integer>) null));
    assertThrows(
        NullPointerException.class,
        () ->
            Result.zipAll(
                ONE,
                TWO,
                THREE,
                FOUR,
                FIVE,
                SIX,
                SEVEN,
                (Function7<Integer, Integer, Integer, Integer, Integer, Integer, Integer, Integer>)
                    null));
    assertThrows(
        NullPointerException.class,
        () ->
            Result.zipAll(
                ONE,
                TWO,
                THREE,
                FOUR,
                FIVE,
                SIX,
                SEVEN,
                EIGHT,
                (Function8<
                        Integer,
                        Integer,
                        Integer,
                        Integer,
                        Integer,
                        Integer,
                        Integer,
                        Integer,
                        Integer>)
                    null));
  }
}
