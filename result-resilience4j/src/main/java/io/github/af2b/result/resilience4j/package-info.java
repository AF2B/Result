/**
 * Resilience4j for {@link io.github.af2b.result.Result}: a step that returns an error is retried by
 * {@link io.github.af2b.result.resilience4j.ResultRetries} and counted as a failure by {@link
 * io.github.af2b.result.resilience4j.ResultCircuitBreakers}, as a step that throws would be.
 *
 * @since 7
 */
package io.github.af2b.result.resilience4j;
