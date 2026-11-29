package io.github.af2b.result.jqwik;

import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import java.util.Set;
import java.util.stream.Collectors;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.providers.ArbitraryProvider;
import net.jqwik.api.providers.TypeUsage;

/**
 * Lets jqwik generate {@code @ForAll} parameters of type {@link Result} and {@link NonEmptyList}
 * from the arbitraries of their type arguments. jqwik finds it by itself: there is nothing to
 * register.
 *
 * @since 4
 */
public final class ResultArbitraryProvider implements ArbitraryProvider {

  private static final int VALUE_TYPE = 0;
  private static final int ERROR_TYPE = 1;
  private static final int ELEMENT_TYPE = 0;

  /** Builds the provider; jqwik calls it. */
  public ResultArbitraryProvider() {}

  @Override
  public boolean canProvideFor(TypeUsage targetType) {
    return targetType.isOfType(Result.class) || targetType.isOfType(NonEmptyList.class);
  }

  @Override
  public Set<Arbitrary<?>> provideFor(TypeUsage targetType, SubtypeProvider subtypeProvider) {
    if (targetType.isOfType(Result.class)) {
      return subtypeProvider
          .resolveAndCombine(
              targetType.getTypeArgument(VALUE_TYPE), targetType.getTypeArgument(ERROR_TYPE))
          .map(both -> results(both.get(VALUE_TYPE), both.get(ERROR_TYPE)))
          .collect(Collectors.toSet());
    }
    return subtypeProvider.apply(targetType.getTypeArgument(ELEMENT_TYPE)).stream()
        .map(ResultArbitraryProvider::nonEmptyLists)
        .collect(Collectors.toSet());
  }

  // jqwik hands over arbitraries of unknown types; the declared type of the parameter matches them.
  @SuppressWarnings("unchecked")
  private static Arbitrary<?> results(Arbitrary<?> values, Arbitrary<?> errors) {
    return ResultArbitraries.results((Arbitrary<Object>) values, (Arbitrary<Object>) errors);
  }

  @SuppressWarnings("unchecked")
  private static Arbitrary<?> nonEmptyLists(Arbitrary<?> elements) {
    return ResultArbitraries.nonEmptyLists((Arbitrary<Object>) elements);
  }
}
