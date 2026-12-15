# gRPC and GraphQL

Both protocols have their own way to say that a call failed. These modules translate a returned error into it.

```java
import io.github.af2b.result.Result;

sealed interface PriceError {}
record NoPrice(String plan) implements PriceError {}
record Unavailable() implements PriceError {}

static Result<Long, PriceError> price(String plan) {
  return plan.equals("BASIC") ? Result.ok(45_000L) : Result.err(new NoPrice(plan));
}
```

## gRPC

`result-grpc` completes a unary call from a result. You choose the status of each error:

```java
static void answerPrice(String plan, StreamObserver<Long> answer) {
  GrpcResults.complete(
      answer,
      price(plan),
      error ->
          switch (error) {
            case NoPrice(var unknown) ->
                Status.NOT_FOUND.withDescription("no price for " + unknown);
            case Unavailable() -> Status.UNAVAILABLE;
          });
}
```

An error never maps to `OK`, because the call would then succeed without a value. On the client, `GrpcResults.attempt` reads a failed call as a result with its `Status`.

## GraphQL

`result-graphql` answers a field of GraphQL Java from a result. An error leaves the field `null` and adds an entry to `errors`, at the path of the field:

```java
static DataFetcherResult<Long> priceField(DataFetchingEnvironment environment) {
  return GraphQLResults.toFetcherResult(
      environment,
      price(environment.getArgument("plan")),
      error ->
          switch (error) {
            case NoPrice(var plan) -> "no price for " + plan;
            case Unavailable() -> "try again later";
          });
}
```

Spring for GraphQL accepts the same return value from a controller. The message reaches the client, so keep internal and personal details out of it.
