import org.jspecify.annotations.NullMarked;

/**
 * Logs the errors of a {@link io.github.af2b.result.Result} as structured SLF4J events.
 *
 * @since 9
 */
@NullMarked
module io.github.af2b.result.slf4j {
  requires transitive io.github.af2b.result;
  requires transitive org.slf4j;
  requires static org.jspecify;

  exports io.github.af2b.result.slf4j;
}
