/**
 * JSON support for {@code io.github.af2b.result.Result} with Jackson 2.
 *
 * @since 2
 */
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.jackson {
  requires transitive com.fasterxml.jackson.databind;
  requires transitive io.github.af2b.result;
  requires static org.jspecify;

  exports io.github.af2b.result.jackson;
}
