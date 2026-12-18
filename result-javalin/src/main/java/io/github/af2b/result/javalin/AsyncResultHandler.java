package io.github.af2b.result.javalin;

import io.github.af2b.result.Result;
import io.javalin.http.Context;
import java.util.concurrent.CompletionStage;

/**
 * A Javalin handler that returns a result later; {@link JavalinResults#async} turns it into a
 * {@link io.javalin.http.Handler}.
 *
 * @param <T> type of the value
 * @param <E> type of the error
 * @since 9
 */
@FunctionalInterface
public interface AsyncResultHandler<T, E> {

  /**
   * Handles one request.
   *
   * @param context the request and its response
   * @return the stage that completes with the result to answer; a stage that fails goes to the
   *     exception handlers of Javalin
   * @throws Exception an unexpected failure, which goes to the exception handlers of Javalin
   */
  CompletionStage<Result<T, E>> handle(Context context) throws Exception;
}
