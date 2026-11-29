/**
 * JSON support for {@code io.github.af2b.result.Result} with Jackson 3.
 *
 * @since 3
 */
// The name says which Jackson it is for, so it ends in a digit on purpose.
@SuppressWarnings("module")
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.jackson3 {
  requires transitive io.github.af2b.result;
  requires transitive tools.jackson.databind;
  requires static org.jspecify;

  exports io.github.af2b.result.jackson3;
}
