/**
 * jqwik arbitraries for {@code io.github.af2b.result.Result}, for property tests.
 *
 * @since 4
 */
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.jqwik {
  requires transitive io.github.af2b.result;
  requires transitive net.jqwik.api;
  requires static org.jspecify;

  exports io.github.af2b.result.jqwik;

  provides net.jqwik.api.providers.ArbitraryProvider with
      io.github.af2b.result.jqwik.ResultArbitraryProvider;
}
