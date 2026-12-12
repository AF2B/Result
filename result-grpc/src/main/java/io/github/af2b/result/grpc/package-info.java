/**
 * gRPC for {@link io.github.af2b.result.Result}: a service answers a call with {@link
 * io.github.af2b.result.grpc.GrpcResults#complete}, and a client reads a failed call as an error
 * with {@link io.github.af2b.result.grpc.GrpcResults#attempt}.
 *
 * @since 7
 */
package io.github.af2b.result.grpc;
