/**
 * Spring Batch support for {@code io.github.af2b.result.Result}.
 *
 * @since 9
 */
// Spring Batch ships automatic modules only; their types are part of this API, so the consumer
// reads them through this module.
@SuppressWarnings({"requires-automatic", "requires-transitive-automatic"})
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.spring.batch {
  requires transitive io.github.af2b.result;
  requires transitive spring.batch.core;
  requires transitive spring.batch.infrastructure;
  requires static org.jspecify;

  exports io.github.af2b.result.spring.batch;
}
