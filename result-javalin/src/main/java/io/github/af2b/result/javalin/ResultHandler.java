package io.github.af2b.result.javalin;

import io.github.af2b.result.Result;
import io.javalin.http.Context;

/**
 * A Javalin handler that returns a result instead of writing the response; {@link
 * JavalinResults#handler} turns it into a {@link io.javalin.http.Handler}.
 *
 * @param <T> type of the value
 * @param <E> type of the error
 * @since 9
 */
@FunctionalInterface
public interface ResultHandler<T, E> {

  /**
   * Handles one request.
   *
   * @param context the request and its response; set a status such as {@code 201 Created} here for
   *     a success
   * @return the result to answer
   * @throws Exception an unexpected failure, which goes to the exception handlers of Javalin
   */
  Result<T, E> handle(Context context) throws Exception;
}
