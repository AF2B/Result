package io.github.af2b.result.jqwik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Example;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

class ResultArbitrariesTest {

  private static final int SAMPLES = 200;
  private static final String ERROR = "broken";

  @Example
  void resultsGivesBothCases() {
    Set<Boolean> cases =
        ResultArbitraries.results(Arbitraries.integers(), Arbitraries.just(ERROR))
            .sampleStream()
            .limit(SAMPLES)
            .map(Result::isOk)
            .collect(Collectors.toSet());
    assertEquals(Set.of(true, false), cases);
  }

  @Example
  void oksGivesOnlySuccesses() {
    assertTrue(
        ResultArbitraries.<Integer, String>oks(Arbitraries.integers())
            .sampleStream()
            .limit(SAMPLES)
            .allMatch(Result::isOk));
  }

  @Example
  void errsGivesOnlyFailures() {
    assertTrue(
        ResultArbitraries.<Integer, String>errs(Arbitraries.just(ERROR))
            .sampleStream()
            .limit(SAMPLES)
            .allMatch(result -> result.equals(Result.err(ERROR))));
  }

  @Example
  void nonEmptyListsTakeTheirElementsFromTheArbitrary() {
    Arbitrary<NonEmptyList<Integer>> lists =
        ResultArbitraries.nonEmptyLists(Arbitraries.integers().between(1, 3));
    assertTrue(
        lists
            .sampleStream()
            .limit(SAMPLES)
            .allMatch(list -> list.stream().allMatch(element -> element >= 1 && element <= 3)));
    assertTrue(lists.sampleStream().limit(SAMPLES).anyMatch(list -> list.size() > 1));
  }

  @Example
  void rejectsNull() {
    assertThrows(NullPointerException.class, () -> ResultArbitraries.oks(null));
    assertThrows(NullPointerException.class, () -> ResultArbitraries.errs(null));
    assertThrows(NullPointerException.class, () -> ResultArbitraries.nonEmptyLists(null));
  }

  @Property
  void generatesResultParameters(
      @ForAll Result<@IntRange(min = 1, max = 9) Integer, String> result) {
    result.ifOk(value -> assertTrue(value >= 1 && value <= 9));
  }

  @Property
  void generatesNonEmptyListParameters(
      @ForAll NonEmptyList<@IntRange(min = 1, max = 9) Integer> list) {
    assertFalse(list.toList().isEmpty());
    assertTrue(list.stream().allMatch(element -> element >= 1 && element <= 9));
  }

  @Example
  void providerAnswersOnlyForItsTypes() {
    var provider = new ResultArbitraryProvider();
    assertTrue(provider.canProvideFor(net.jqwik.api.providers.TypeUsage.of(Result.class)));
    assertTrue(provider.canProvideFor(net.jqwik.api.providers.TypeUsage.of(NonEmptyList.class)));
    assertFalse(provider.canProvideFor(net.jqwik.api.providers.TypeUsage.of(List.class)));
  }
}
