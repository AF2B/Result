package io.github.af2b.result.jqwik;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import io.github.af2b.result.Partition;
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
  void nonEmptySetsTakeTheirElementsFromTheArbitrary() {
    Arbitrary<NonEmptySet<Integer>> sets =
        ResultArbitraries.nonEmptySets(Arbitraries.integers().between(1, 3));
    assertTrue(
        sets.sampleStream()
            .limit(SAMPLES)
            .allMatch(set -> set.stream().allMatch(element -> element >= 1 && element <= 3)));
    assertTrue(sets.sampleStream().limit(SAMPLES).anyMatch(set -> set.size() > 1));
  }

  @Example
  void nonEmptyMapsTakeTheirEntriesFromTheArbitraries() {
    Arbitrary<NonEmptyMap<Integer, String>> maps =
        ResultArbitraries.nonEmptyMaps(
            Arbitraries.integers().between(1, 3), Arbitraries.just(ERROR));
    assertTrue(
        maps.sampleStream()
            .limit(SAMPLES)
            .allMatch(map ->
                map.stream()
                    .allMatch(entry ->
                        entry.getKey() >= 1
                            && entry.getKey() <= 3
                            && entry.getValue().equals(ERROR))));
    assertTrue(maps.sampleStream().limit(SAMPLES).anyMatch(map -> map.size() > 1));
  }

  @Example
  void errorContextsTakeTheirErrorAndStepsFromTheArbitraries() {
    Arbitrary<ErrorContext<String>> contexts =
        ResultArbitraries.errorContexts(Arbitraries.just(ERROR), Arbitraries.of("load", "save"));
    assertTrue(
        contexts
            .sampleStream()
            .limit(SAMPLES)
            .allMatch(context ->
                context.error().equals(ERROR)
                    && context.trail().stream().allMatch(Set.of("load", "save")::contains)));
    assertTrue(
        contexts.sampleStream().limit(SAMPLES).anyMatch(context -> context.trail().size() > 1));
  }

  @Example
  void partitionsTakeTheirValuesAndErrorsFromTheArbitraries() {
    Arbitrary<Partition<Integer, String>> partitions =
        ResultArbitraries.partitions(Arbitraries.integers().between(1, 3), Arbitraries.just(ERROR));
    assertTrue(
        partitions
            .sampleStream()
            .limit(SAMPLES)
            .allMatch(partition ->
                partition.values().stream().allMatch(value -> value >= 1 && value <= 3)
                    && partition.errors().stream().allMatch(ERROR::equals)));
    assertTrue(
        partitions
            .sampleStream()
            .limit(SAMPLES)
            .anyMatch(partition -> !partition.values().isEmpty() && !partition.errors().isEmpty()));
  }

  @Example
  void rejectsNull() {
    assertThrows(NullPointerException.class, () -> ResultArbitraries.oks(null));
    assertThrows(NullPointerException.class, () -> ResultArbitraries.errs(null));
    assertThrows(NullPointerException.class, () -> ResultArbitraries.nonEmptyLists(null));
    assertThrows(NullPointerException.class, () -> ResultArbitraries.nonEmptySets(null));
    assertThrows(
        NullPointerException.class,
        () -> ResultArbitraries.nonEmptyMaps(null, Arbitraries.just(ERROR)));
    assertThrows(
        NullPointerException.class,
        () -> ResultArbitraries.nonEmptyMaps(Arbitraries.integers(), null));
    assertThrows(
        NullPointerException.class,
        () -> ResultArbitraries.errorContexts(null, Arbitraries.strings()));
    assertThrows(
        NullPointerException.class,
        () -> ResultArbitraries.errorContexts(Arbitraries.just(ERROR), null));
    assertThrows(
        NullPointerException.class,
        () -> ResultArbitraries.partitions(null, Arbitraries.just(ERROR)));
    assertThrows(
        NullPointerException.class,
        () -> ResultArbitraries.partitions(Arbitraries.integers(), null));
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

  @Property
  void generatesNonEmptySetParameters(
      @ForAll NonEmptySet<@IntRange(min = 1, max = 9) Integer> set) {
    assertFalse(set.toSet().isEmpty());
    assertTrue(set.stream().allMatch(element -> element >= 1 && element <= 9));
  }

  @Property
  void generatesNonEmptyMapParameters(
      @ForAll
          NonEmptyMap<@IntRange(min = 1, max = 9) Integer, @IntRange(min = 10, max = 19) Integer>
              map) {
    assertFalse(map.toMap().isEmpty());
    assertTrue(
        map.stream()
            .allMatch(entry ->
                entry.getKey() >= 1
                    && entry.getKey() <= 9
                    && entry.getValue() >= 10
                    && entry.getValue() <= 19));
  }

  @Property
  void generatesErrorContextParameters(
      @ForAll ErrorContext<@IntRange(min = 1, max = 9) Integer> context) {
    assertTrue(context.error() >= 1 && context.error() <= 9);
    assertFalse(context.trail().toList().isEmpty());
  }

  @Property
  void generatesPartitionParameters(
      @ForAll
          Partition<@IntRange(min = 1, max = 9) Integer, @IntRange(min = 10, max = 19) Integer>
              partition) {
    assertTrue(partition.values().stream().allMatch(value -> value >= 1 && value <= 9));
    assertTrue(partition.errors().stream().allMatch(error -> error >= 10 && error <= 19));
  }

  @Property
  void generatesAResultWithAnErrorContext(
      @ForAll Result<Integer, ErrorContext<@IntRange(min = 1, max = 9) Integer>> result) {
    result.ifErr(context -> assertTrue(context.error() >= 1 && context.error() <= 9));
  }

  @Example
  void providerAnswersOnlyForItsTypes() {
    var provider = new ResultArbitraryProvider();
    assertTrue(provider.canProvideFor(net.jqwik.api.providers.TypeUsage.of(Result.class)));
    assertTrue(provider.canProvideFor(net.jqwik.api.providers.TypeUsage.of(NonEmptyList.class)));
    assertTrue(provider.canProvideFor(net.jqwik.api.providers.TypeUsage.of(NonEmptySet.class)));
    assertTrue(provider.canProvideFor(net.jqwik.api.providers.TypeUsage.of(NonEmptyMap.class)));
    assertTrue(provider.canProvideFor(net.jqwik.api.providers.TypeUsage.of(ErrorContext.class)));
    assertTrue(provider.canProvideFor(net.jqwik.api.providers.TypeUsage.of(Partition.class)));
    assertFalse(provider.canProvideFor(net.jqwik.api.providers.TypeUsage.of(List.class)));
    assertEquals(
        Set.of(),
        provider.provideFor(net.jqwik.api.providers.TypeUsage.of(List.class), type -> Set.of()));
  }
}
