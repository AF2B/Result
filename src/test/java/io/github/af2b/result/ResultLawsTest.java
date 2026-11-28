package io.github.af2b.result;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.function.Function;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/** Laws every result obeys, checked on generated values. */
class ResultLawsTest {

  private static final int MAX_ERROR_LENGTH = 5;
  private static final int MAX_RESULTS = 8;
  private static final int DIVISOR = 2;
  private static final String ODD = "odd";
  private static final String NEGATIVE = "negative";

  private static Integer increment(Integer value) {
    return value + 1;
  }

  private static Integer twice(Integer value) {
    return value * DIVISOR;
  }

  private static Result<Integer, String> halve(int value) {
    return value % DIVISOR == 0 ? Result.ok(value / DIVISOR) : Result.err(ODD);
  }

  private static Result<Integer, String> positive(int value) {
    return value > 0 ? Result.ok(value) : Result.err(NEGATIVE);
  }

  @Provide
  Arbitrary<Result<Integer, String>> results() {
    Arbitrary<Result<Integer, String>> successes = Arbitraries.integers().map(Result::ok);
    Arbitrary<Result<Integer, String>> failures =
        Arbitraries.strings().ofMaxLength(MAX_ERROR_LENGTH).map(Result::err);
    return Arbitraries.oneOf(List.of(successes, failures));
  }

  @Provide
  Arbitrary<List<Result<Integer, String>>> manyResults() {
    return results().list().ofMaxSize(MAX_RESULTS);
  }

  @Property
  void mappingTheIdentityChangesNothing(@ForAll("results") Result<Integer, String> result) {
    assertEquals(result, result.map(Function.identity()));
  }

  @Property
  void mappingTwiceEqualsMappingTheComposition(@ForAll("results") Result<Integer, String> result) {
    Function<Integer, Integer> increment = ResultLawsTest::increment;
    Function<Integer, Integer> twice = ResultLawsTest::twice;

    assertEquals(result.map(increment).map(twice), result.map(increment.andThen(twice)));
  }

  @Property
  void chainingFromASuccessAppliesTheStep(@ForAll int value) {
    assertEquals(halve(value), Result.<Integer, String>ok(value).flatMap(ResultLawsTest::halve));
  }

  @Property
  void chainingIntoASuccessChangesNothing(@ForAll("results") Result<Integer, String> result) {
    assertEquals(result, result.flatMap(Result::ok));
  }

  @Property
  void chainingIsAssociative(@ForAll("results") Result<Integer, String> result) {
    assertEquals(
        result.flatMap(ResultLawsTest::halve).flatMap(ResultLawsTest::positive),
        result.flatMap(value -> halve(value).flatMap(ResultLawsTest::positive)));
  }

  @Property
  void partitionKeepsEveryValueAndError(
      @ForAll("manyResults") List<Result<Integer, String>> results) {
    var split = Result.partition(results);
    long failures = results.stream().filter(result -> result.toOptional().isEmpty()).count();

    assertEquals(results.size(), split.values().size() + split.errors().size());
    assertEquals(failures, split.errors().size());
  }

  @Property
  void keepingEveryErrorAgreesWithPartition(
      @ForAll("manyResults") List<Result<Integer, String>> results) {
    var split = Result.partition(results);

    Result<List<Integer>, List<String>> expected =
        split.errors().isEmpty() ? Result.ok(split.values()) : Result.err(split.errors());

    assertEquals(expected, Result.sequenceAll(results).mapError(NonEmptyList::toList));
  }

  @Property
  void stoppingAtTheFirstErrorAgreesWithPartition(
      @ForAll("manyResults") List<Result<Integer, String>> results) {
    var split = Result.partition(results);

    Result<List<Integer>, String> expected =
        split.errors().isEmpty() ? Result.ok(split.values()) : Result.err(split.errors().get(0));

    assertEquals(expected, Result.sequence(results));
  }
}
