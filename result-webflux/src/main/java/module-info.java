/**
 * Spring WebFlux support for {@code io.github.af2b.result.Result}.
 *
 * @since 6
 */
// Spring is made of automatic modules: it declares no module of its own to require.
@SuppressWarnings({"requires-automatic", "requires-transitive-automatic"})
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.webflux {
  requires transitive io.github.af2b.result;
  requires transitive spring.core;
  requires transitive spring.web;
  requires transitive spring.webflux;
  requires transitive reactor.core;
  requires transitive org.reactivestreams;
  requires static org.jspecify;
  requires static spring.context;

  exports io.github.af2b.result.webflux;
}
