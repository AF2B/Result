/**
 * Answers reactive HTTP requests with a {@link io.github.af2b.result.Result}: the value becomes the
 * body, and the error an RFC 9457 problem detail. Register {@link
 * io.github.af2b.result.webflux.ResultResponseHandler} to return results, or a {@code Mono} of a
 * result, from controllers, or call {@link io.github.af2b.result.webflux.ResultResponses} where a
 * {@code ResponseEntity} is needed.
 *
 * @since 6
 */
package io.github.af2b.result.webflux;
