/**
 * A typed success or failure, matched exhaustively. Every type in the module is non-null unless
 * marked otherwise.
 *
 * @since 1
 */
@org.jspecify.annotations.NullMarked
module io.github.af2b.result {
  requires static com.google.errorprone.annotations;
  requires static org.jspecify;

  exports io.github.af2b.result;
}
