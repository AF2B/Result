/**
 * Spring Boot auto-configuration for {@code io.github.af2b.result.Result}.
 *
 * @since 6
 */
// Spring is made of automatic modules: it declares no module of its own to require.
@SuppressWarnings({"requires-automatic", "requires-transitive-automatic"})
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.spring.boot {
  requires transitive io.github.af2b.result;
  requires transitive spring.boot.autoconfigure;
  requires spring.beans;
  requires spring.boot;
  requires spring.context;
  requires spring.core;
  requires org.apache.commons.logging;
  requires static io.github.af2b.result.jackson3;
  requires static io.github.af2b.result.spring;
  requires static io.github.af2b.result.spring.tx;
  requires static io.github.af2b.result.webflux;
  requires static io.swagger.v3.oas.models;
  requires static org.springdoc.openapi.common;
  requires static org.jspecify;
  requires static spring.web;

  exports io.github.af2b.result.spring.boot;

  // Spring reads the configuration classes by reflection.
  opens io.github.af2b.result.spring.boot to
      spring.core,
      spring.beans,
      spring.context;
}
