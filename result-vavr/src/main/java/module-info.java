/**
 * Conversions between {@code io.github.af2b.result.Result} and Vavr.
 *
 * @since 4
 */
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.vavr {
  requires transitive io.github.af2b.result;
  requires transitive io.vavr;
  requires static org.jspecify;

  exports io.github.af2b.result.vavr;
}
