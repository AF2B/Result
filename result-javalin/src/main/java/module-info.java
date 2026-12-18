/**
 * Javalin support for {@code io.github.af2b.result.Result}.
 *
 * @since 9
 */
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.javalin {
  requires transitive io.github.af2b.result;
  requires transitive io.javalin;
  requires static org.jspecify;

  exports io.github.af2b.result.javalin;
}
