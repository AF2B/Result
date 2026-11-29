/**
 * AssertJ assertions for {@code io.github.af2b.result.Result}, for tests.
 *
 * @since 3
 */
// AssertJ is an automatic module: it declares no module of its own to require.
@SuppressWarnings("requires-transitive-automatic")
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.assertj {
  requires transitive io.github.af2b.result;
  requires transitive org.assertj.core;
  requires static org.jspecify;

  exports io.github.af2b.result.assertj;
}
