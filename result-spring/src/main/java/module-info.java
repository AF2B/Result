/**
 * Spring MVC support for {@code io.github.af2b.result.Result}.
 *
 * @since 4
 */
// Spring is made of automatic modules: it declares no module of its own to require.
@SuppressWarnings({"requires-automatic", "requires-transitive-automatic"})
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.spring {
  requires transitive io.github.af2b.result;
  requires transitive spring.beans;
  requires transitive spring.context;
  requires transitive spring.core;
  requires transitive spring.web;
  requires transitive spring.webmvc;
  requires static jakarta.servlet;
  requires static org.jspecify;

  exports io.github.af2b.result.spring;
}
