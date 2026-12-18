/**
 * Bridges between {@code io.github.af2b.result.Result} and the HTTP client of the JDK.
 *
 * @since 9
 */
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.http {
  requires transitive io.github.af2b.result;
  requires transitive java.net.http;
  requires static org.jspecify;

  exports io.github.af2b.result.http;
}
