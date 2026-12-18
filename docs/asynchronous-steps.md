# Asynchronous steps

Steps that run on other threads give a `CompletionStage` of a result. This guide shows how to chain them and how to wait for many.

## Chain without nesting

`ResultStages` chains stages the way `Result` chains values: the first error skips the next steps.

```java
static CompletionStage<Result<Integer, String>> priceOf(String plan) {
  return CompletableFuture.completedStage(
      plan.equals("BASIC") ? Result.ok(45_000) : Result.err("no plan " + plan));
}

static CompletionStage<Result<Integer, String>> priceWithFee(String plan) {
  return ResultStages.map(priceOf(plan), price -> price + 1_000);
}
```

`flatMap` takes a step that gives a result, and `compose` a step that gives a stage of one.

## Handle the error of a stage

The error of a stage is handled the way the error of a result is. A plan without a price falls back to the price of the basic plan, and an error that remains says which step failed:

```java
static CompletionStage<Result<Integer, ErrorContext<String>>> quotedPrice(String plan) {
  var priced = ResultStages.orElseCompose(priceOf(plan), missing -> priceOf("BASIC"));
  return ResultStages.context(priced, "pricing plan " + plan);
}
```

`recover` replaces an error with a value, `orElse` with a result given at once, and `orElseCompose` with a stage of one. `recover(stage, errorCase, ...)` handles one case of a sealed error and keeps the others.

## Wait for all, or stop at the first error

To run a step for every item concurrently, choose what an error does to the others:

| Method | Waits for | Gives |
|---|---|---|
| `Result.traverseAsync`, `sequenceAsync` | every stage | the values, or the first error in the order of the items |
| `Result.traverseAllAsync`, `sequenceAllAsync` | every stage | the values, or every error in the order of the items |
| `ResultStages.traverseFailFast`, `sequenceFailFast` | the first error | the values, or the first error to complete; the other stages are cancelled |

Stop early when the other answers are useless after one error, such as pricing every member of a pre-invoice that will not close:

```java
static Result<Integer, String> lookUpPrice(String plan) {
  return plan.equals("BASIC") ? Result.ok(45_000) : Result.err("no plan " + plan);
}

static CompletionStage<Result<List<Integer>, String>> pricesOrFirstError(
    List<String> plans, Executor executor) {
  return ResultStages.traverseFailFast(
      plans,
      plan -> CompletableFuture.supplyAsync(() -> lookUpPrice(plan), executor));
}
```

Wait for all when every answer matters, such as validating every line of a file to report them together.

## What cancelling does

A cancelled `CompletableFuture` completes with a `CancellationException` at once, so nothing waits on it. Cancelling the stage that `FailFast` methods give, or a timeout on it such as `orTimeout`, cancels the stages left too. It does not interrupt the thread that computes it: a step started with `supplyAsync` runs to its end, and its value is dropped. A step that holds a costly resource checks for itself whether it is still wanted.

## Failures are not errors

An error is an expected outcome, in the result. A failure is an exception that completed the stage: a bug, or a dependency that broke. Both `Async` and `FailFast` methods let failures through as failed stages, so a `whenComplete` or `exceptionally` at the edge sees them.

When a library reports an expected outcome by failing its stage, `Result.fromStage` turns that exception into an error, as `Result.attempt` does for code that answers at once. It looks inside a `CompletionException` or an `ExecutionException`, and any other failure still fails the stage:

```java
static CompletionStage<Result<String, IOException>> movementFile(
    CompletionStage<String> download) {
  return Result.fromStage(IOException.class, download);
}
```
