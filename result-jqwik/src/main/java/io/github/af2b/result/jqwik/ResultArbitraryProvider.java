package io.github.af2b.result.jqwik;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.NonEmptyMap;
import io.github.af2b.result.NonEmptySet;
import io.github.af2b.result.Partition;
import io.github.af2b.result.Result;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.providers.ArbitraryProvider;
import net.jqwik.api.providers.TypeUsage;

/**
 * Lets jqwik generate {@code @ForAll} parameters of type {@link Result}, {@link NonEmptyList},
 * {@link NonEmptySet}, {@link NonEmptyMap}, {@link ErrorContext} and {@link Partition} from the
 * arbitraries of their type arguments. jqwik finds it by itself: there is nothing to register.
 *
 * @since 4
 */
public final class ResultArbitraryProvider implements ArbitraryProvider {

  private static final int FIRST_TYPE = 0;
  private static final int SECOND_TYPE = 1;

  // Each type with one type argument, and how it is built from the arbitrary of that argument.
  private static final List<OfOne> OF_ONE =
      List.of(
          new OfOne(NonEmptyList.class, ResultArbitraryProvider::nonEmptyLists),
          new OfOne(NonEmptySet.class, ResultArbitraryProvider::nonEmptySets),
          new OfOne(ErrorContext.class, ResultArbitraryProvider::errorContexts));

  // Each type with two type arguments, and how it is built from the arbitraries of both.
  private static final List<OfTwo> OF_TWO =
      List.of(
          new OfTwo(Result.class, ResultArbitraryProvider::results),
          new OfTwo(NonEmptyMap.class, ResultArbitraryProvider::nonEmptyMaps),
          new OfTwo(Partition.class, ResultArbitraryProvider::partitions));

  /** Builds the provider; jqwik calls it. */
  public ResultArbitraryProvider() {}

  @Override
  public boolean canProvideFor(TypeUsage targetType) {
    return OF_ONE.stream().anyMatch(kind -> targetType.isOfType(kind.type()))
        || OF_TWO.stream().anyMatch(kind -> targetType.isOfType(kind.type()));
  }

  @Override
  public Set<Arbitrary<?>> provideFor(TypeUsage targetType, SubtypeProvider subtypeProvider) {
    for (OfOne kind : OF_ONE) {
      if (targetType.isOfType(kind.type())) {
        return subtypeProvider.apply(targetType.getTypeArgument(FIRST_TYPE)).stream()
            .map(kind.build())
            .collect(Collectors.toSet());
      }
    }
    for (OfTwo kind : OF_TWO) {
      if (targetType.isOfType(kind.type())) {
        return subtypeProvider
            .resolveAndCombine(
                targetType.getTypeArgument(FIRST_TYPE), targetType.getTypeArgument(SECOND_TYPE))
            .map(both -> kind.build().apply(both.get(FIRST_TYPE), both.get(SECOND_TYPE)))
            .collect(Collectors.toSet());
      }
    }
    return Set.of();
  }

  private record OfOne(Class<?> type, Function<Arbitrary<?>, Arbitrary<?>> build) {}

  private record OfTwo(Class<?> type, BiFunction<Arbitrary<?>, Arbitrary<?>, Arbitrary<?>> build) {}

  // jqwik hands over arbitraries of unknown types; the declared type of the parameter matches them.
  @SuppressWarnings("unchecked")
  private static Arbitrary<?> results(Arbitrary<?> values, Arbitrary<?> errors) {
    return ResultArbitraries.results((Arbitrary<Object>) values, (Arbitrary<Object>) errors);
  }

  @SuppressWarnings("unchecked")
  private static Arbitrary<?> nonEmptyLists(Arbitrary<?> elements) {
    return ResultArbitraries.nonEmptyLists((Arbitrary<Object>) elements);
  }

  @SuppressWarnings("unchecked")
  private static Arbitrary<?> nonEmptySets(Arbitrary<?> elements) {
    return ResultArbitraries.nonEmptySets((Arbitrary<Object>) elements);
  }

  @SuppressWarnings("unchecked")
  private static Arbitrary<?> nonEmptyMaps(Arbitrary<?> keys, Arbitrary<?> values) {
    return ResultArbitraries.nonEmptyMaps((Arbitrary<Object>) keys, (Arbitrary<Object>) values);
  }

  // The steps of a generated context are any strings: no step of a trail is ever read as code.
  @SuppressWarnings("unchecked")
  private static Arbitrary<?> errorContexts(Arbitrary<?> errors) {
    return ResultArbitraries.errorContexts((Arbitrary<Object>) errors, Arbitraries.strings());
  }

  @SuppressWarnings("unchecked")
  private static Arbitrary<?> partitions(Arbitrary<?> values, Arbitrary<?> errors) {
    return ResultArbitraries.partitions((Arbitrary<Object>) values, (Arbitrary<Object>) errors);
  }
}
