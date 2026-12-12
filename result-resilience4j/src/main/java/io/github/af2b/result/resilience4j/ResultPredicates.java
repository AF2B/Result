package io.github.af2b.result.resilience4j;

import io.github.af2b.result.Result;
import java.util.function.Predicate;

// Shared by the retry and the circuit breaker classes without making either load the other, whose
// library may be absent.
final class ResultPredicates {

  private ResultPredicates() {}

  // Accepts the errors the predicate accepts; a success or a null result is not one of them.
  static <T, E> Predicate<Result<T, E>> isError(Predicate<? super E> accepted) {
    return result -> result instanceof Result.Err<T, E>(var error) && accepted.test(error);
  }
}
