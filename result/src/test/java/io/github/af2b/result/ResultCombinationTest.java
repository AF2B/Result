package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.errorprone.annotations.CanIgnoreReturnValue;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class ResultCombinationTest {

  private static final int FIRST = 1;
  private static final int SECOND = 2;
  private static final String LEFT = "left";
  private static final String RIGHT = "right";

  private static final Result<Integer, String> ONE = Result.ok(FIRST);
  private static final Result<Integer, String> TWO = Result.ok(SECOND);
  private static final Result<Integer, String> LEFT_ERROR = Result.err(LEFT);
  private static final Result<Integer, String> RIGHT_ERROR = Result.err(RIGHT);

  // Like fail(), it stands in for a value of any type.
  @SuppressWarnings("TypeParameterUnusedInFormals")
  @CanIgnoreReturnValue
  private static <T> T never() {
    return fail("the function must not be called");
  }

  @Test
  void zipsTwoSuccesses() {
    assertEquals(Result.ok(FIRST + SECOND), ONE.zip(TWO, Integer::sum));
  }

  @Test
  void zipStopsAtTheFirstError() {
    assertEquals(LEFT_ERROR, LEFT_ERROR.zip(RIGHT_ERROR, (first, second) -> never()));
    assertEquals(RIGHT_ERROR, ONE.zip(RIGHT_ERROR, (first, second) -> never()));
  }

  @Test
  void zipAllCombinesTwoSuccesses() {
    assertEquals(Result.ok(FIRST + SECOND), Result.zipAll(ONE, TWO, Integer::sum));
  }

  @Test
  void zipAllKeepsEveryError() {
    assertEquals(
        Result.err(new NonEmptyList<>(LEFT, List.of(RIGHT))),
        Result.zipAll(LEFT_ERROR, RIGHT_ERROR, (first, second) -> never()));
    assertEquals(
        Result.err(NonEmptyList.of(LEFT)),
        Result.zipAll(LEFT_ERROR, TWO, (first, second) -> never()));
    assertEquals(
        Result.err(NonEmptyList.of(RIGHT)),
        Result.zipAll(ONE, RIGHT_ERROR, (first, second) -> never()));
  }

  @Test
  void partitionsInTheOriginalOrder() {
    var split = Result.partition(List.of(ONE, LEFT_ERROR, TWO, RIGHT_ERROR));

    assertEquals(new Partition<>(List.of(FIRST, SECOND), List.of(LEFT, RIGHT)), split);
  }

  @Test
  void traverseAllVisitsEveryItemAndKeepsEveryError() {
    Result<List<Integer>, NonEmptyList<String>> outcome =
        Result.traverseAll(List.of(LEFT, "ok", RIGHT), ResultCombinationTest::lengthOfOk);

    assertEquals(Result.err(new NonEmptyList<>(LEFT, List.of(RIGHT))), outcome);
  }

  @Test
  void sequenceAllGivesEveryValueWhenNoneFails() {
    assertEquals(Result.ok(List.of(FIRST, SECOND)), Result.sequenceAll(List.of(ONE, TWO)));
  }

  @Test
  void collectsAStreamUntilTheFirstError() {
    Result<List<Integer>, String> complete = Stream.of(ONE, TWO).collect(Result.toResultList());
    Result<List<Integer>, String> broken =
        Stream.of(ONE, LEFT_ERROR, RIGHT_ERROR).collect(Result.toResultList());

    assertEquals(Result.ok(List.of(FIRST, SECOND)), complete);
    assertEquals(Result.err(LEFT), broken);
  }

  @Test
  void stopsReadingAStreamAtTheFirstError() {
    var read = new AtomicInteger();

    Result<List<Integer>, String> outcome =
        Result.sequence(
            Stream.iterate(FIRST, value -> value + 1)
                .peek(value -> read.incrementAndGet())
                .map(value -> value == SECOND ? LEFT_ERROR : Result.<Integer, String>ok(value)));

    assertEquals(Result.err(LEFT), outcome);
    assertEquals(SECOND, read.get());
  }

  @Test
  void traverseAllOfAStreamKeepsEveryErrorInOrder() {
    assertEquals(
        Result.err(new NonEmptyList<>(LEFT, List.of(RIGHT))),
        Result.traverseAll(Stream.of(LEFT, "ok", RIGHT), ResultCombinationTest::lengthOfOk));
    assertEquals(
        Result.ok(List.of(FIRST, SECOND)),
        Result.<Integer, String>sequenceAll(Stream.of(ONE, TWO)));
    assertEquals(
        "items",
        assertThrows(
                NullPointerException.class,
                () -> Result.traverseAll((Stream<String>) null, ResultCombinationTest::lengthOfOk))
            .getMessage());
  }

  @Test
  void traversesAFiniteStream() {
    assertEquals(
        Result.ok(List.of(FIRST, SECOND)),
        Result.traverse(Stream.of(FIRST, SECOND), Result::<Integer, String>ok));
  }

  @Test
  void aPartitionNamesAMissingSide() {
    assertEquals(
        "values",
        assertThrows(NullPointerException.class, () -> new Partition<>(null, List.of()))
            .getMessage());
    assertEquals(
        "errors",
        assertThrows(NullPointerException.class, () -> new Partition<>(List.of(), null))
            .getMessage());
  }

  @Test
  void partitionsAStream() {
    Partition<Integer, String> split = Stream.of(ONE, LEFT_ERROR).collect(Result.toPartition());

    assertEquals(new Partition<>(List.of(FIRST), List.of(LEFT)), split);
  }

  @Test
  void buildsANonEmptyListOnlyFromElements() {
    var built = NonEmptyList.<Integer>from(List.of(FIRST, SECOND)).orElseThrow();

    assertEquals(List.of(FIRST, SECOND), built.toList());
    assertEquals(new NonEmptyList<>(FIRST, List.of(SECOND)), built);
    assertTrue(NonEmptyList.from(List.of()).isEmpty());
    assertThrows(UnsupportedOperationException.class, () -> built.toList().add(FIRST));
    assertThrows(NullPointerException.class, () -> NonEmptyList.of(null));
  }

  private static Result<Integer, String> lengthOfOk(String text) {
    return text.equals("ok") ? Result.ok(text.length()) : Result.err(text);
  }

  @Test
  void reducesTheElementsFromTheHead() {
    assertEquals(LEFT, NonEmptyList.of(LEFT).reduce((merged, next) -> never()));
    assertEquals(
        LEFT + "," + RIGHT + "," + LEFT,
        new NonEmptyList<>(LEFT, List.of(RIGHT, LEFT))
            .reduce((merged, next) -> merged + "," + next));
    assertThrows(NullPointerException.class, () -> NonEmptyList.of(LEFT).reduce(null));
    assertThrows(
        NullPointerException.class,
        () -> new NonEmptyList<>(LEFT, List.of(RIGHT)).reduce((merged, next) -> null));
  }

  @Test
  void mergesTheErrorsKeptByZipAll() {
    Result<Integer, String> merged =
        Result.<Integer, Integer, Integer, String>zipAll(
                Result.err(LEFT), Result.err(RIGHT), Integer::sum)
            .mapError(errors -> errors.reduce((first, second) -> first + "+" + second));

    assertEquals(Result.err(LEFT + "+" + RIGHT), merged);
  }
}
