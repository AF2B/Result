/**
 * Jakarta REST support for {@code io.github.af2b.result.Result}.
 *
 * @since 6
 */
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.jaxrs {
  requires transitive io.github.af2b.result;
  requires transitive jakarta.ws.rs;
  requires static org.jspecify;

  exports io.github.af2b.result.jaxrs;
}
