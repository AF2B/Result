/**
 * Retries and circuit breakers of Resilience4j driven by the errors of {@code
 * io.github.af2b.result.Result}.
 *
 * @since 7
 */
// The library ships an automatic module only; its types are part of this API, so the consumer reads
// them through this module.
@SuppressWarnings({"requires-automatic", "requires-transitive-automatic"})
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.resilience4j {
  requires transitive io.github.af2b.result;
  requires static transitive io.github.resilience4j.retry;
  requires static transitive io.github.resilience4j.circuitbreaker;
  requires static org.jspecify;

  exports io.github.af2b.result.resilience4j;
}
