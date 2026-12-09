/**
 * Answers Jakarta REST requests with a {@link io.github.af2b.result.Result}: the value becomes the
 * entity, and the error a response, by default an RFC 9457 {@link
 * io.github.af2b.result.jaxrs.Problem}. Register {@link
 * io.github.af2b.result.jaxrs.ResultResponseFilter} to return results from resource methods.
 *
 * @since 6
 */
package io.github.af2b.result.jaxrs;
