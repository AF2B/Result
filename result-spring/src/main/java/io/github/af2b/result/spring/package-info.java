/**
 * Answers HTTP requests with a {@link io.github.af2b.result.Result}: the value becomes the body,
 * and the error an RFC 9457 problem detail. Register {@link
 * io.github.af2b.result.spring.ResultResponseAdvice} to return results from controllers, or call
 * {@link io.github.af2b.result.spring.ResultResponses} where a {@code ResponseEntity} is needed.
 *
 * @since 4
 */
package io.github.af2b.result.spring;
