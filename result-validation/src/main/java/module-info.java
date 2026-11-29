/**
 * Jakarta Validation for {@code io.github.af2b.result.Result}.
 *
 * @since 4
 */
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.validation {
  requires transitive io.github.af2b.result;
  requires transitive jakarta.validation;
  requires static org.jspecify;

  exports io.github.af2b.result.validation;
}
