/**
 * Bridges between {@code io.github.af2b.result.Result} and gRPC.
 *
 * @since 7
 */
// The library ships an automatic module only; its types are part of this API, so the consumer reads
// them through this module.
@SuppressWarnings({"requires-automatic", "requires-transitive-automatic"})
@org.jspecify.annotations.NullMarked
module io.github.af2b.result.grpc {
  requires transitive io.github.af2b.result;
  requires transitive io.grpc;
  requires transitive io.grpc.stub;
  requires static org.jspecify;

  exports io.github.af2b.result.grpc;
}
