/**
 * Rolls back Spring transactions on errors returned as a {@link io.github.af2b.result.Result}.
 *
 * @since 7
 */
// Spring is made of automatic modules: it declares no module of its own to require.
@SuppressWarnings({"requires-automatic", "requires-transitive-automatic"})
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.spring.tx {
  requires transitive io.github.af2b.result;
  requires transitive spring.aop;
  requires transitive spring.tx;
  requires spring.core;
  requires static com.google.errorprone.annotations;
  requires static org.jspecify;

  exports io.github.af2b.result.spring.tx;
}
