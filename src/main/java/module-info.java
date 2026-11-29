/**
 * A typed success or failure, matched exhaustively. Every type in the module is non-null unless
 * marked otherwise.
 */
@org.jspecify.annotations.NullMarked
module io.github.af2b.result {
  requires static com.fasterxml.jackson.databind;
  requires static com.google.errorprone.annotations;
  requires static org.jspecify;

  exports io.github.af2b.result;
  exports io.github.af2b.result.jackson;
}
