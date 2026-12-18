package io.github.af2b.result.javalin;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import io.javalin.http.Context;
import io.javalin.http.Handler;
import io.javalin.http.HttpStatus;
import java.util.Map;
import java.util.Objects;

/**
 * Answers Javalin requests with a {@link Result}:
 *
 * {@snippet class=io.github.af2b.result.javalin.snippets.JavalinSnippetsTest region=routes}
 *
 * <p>A success answers its value as JSON, with the JSON mapper of Javalin and the status the
 * handler set, {@code 200 OK} by default; a success holding {@link Unit} answers {@code 204 No
 * Content} without a body. A failure answers the problem that the mapper gives for its error, as
 * {@code application/problem+json} with the status of the problem.
 *
 * @since 9
 */
public final class JavalinResults {

  private JavalinResults() {}

  /**
   * Turns a handler that returns a result into a Javalin handler.
   *
   * @param handler returns the result of a request
   * @param errors describes the errors
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the Javalin handler
   */
  public static <T, E> Handler handler(ResultHandler<T, E> handler, ErrorMapper<? super E> errors) {
    Objects.requireNonNull(handler, "handler");
    Objects.requireNonNull(errors, "errors");
    return context -> answer(context, handler.handle(context), errors);
  }

  /**
   * Turns a handler that returns a result later into a Javalin handler, which answers when the
   * result is there without holding a thread meanwhile.
   *
   * @param handler returns the stage of the result of a request
   * @param errors describes the errors
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the Javalin handler
   */
  public static <T, E> Handler async(
      AsyncResultHandler<T, E> handler, ErrorMapper<? super E> errors) {
    Objects.requireNonNull(handler, "handler");
    Objects.requireNonNull(errors, "errors");
    return context -> {
      var stage = Objects.requireNonNull(handler.handle(context), "stage");
      context.future(() ->
          stage
              .toCompletableFuture()
              .thenAccept(
                  result -> answer(context, Objects.requireNonNull(result, "result"), errors)));
    };
  }

  /**
   * Answers a request with a result.
   *
   * @param context the request and its response
   * @param result the result to answer
   * @param errors describes the error of a failure
   * @param <T> type of the value
   * @param <E> type of the error
   */
  public static <T, E> void answer(
      Context context, Result<T, E> result, ErrorMapper<? super E> errors) {
    Objects.requireNonNull(context, "context");
    Objects.requireNonNull(result, "result");
    Objects.requireNonNull(errors, "errors");
    switch (result) {
      case Result.Ok<T, E>(var value) when value == Unit.INSTANCE -> {
        context.status(HttpStatus.NO_CONTENT);
        // No content has no type: Javalin sets its default one on every answer beforehand.
        context.res().setContentType(null);
      }
      case Result.Ok<T, E>(var value) -> context.json(value);
      case Result.Err<T, E>(var error) -> {
        var problem = Objects.requireNonNull(errors.toProblem(error), "problem");
        context
            .status(problem.status())
            .contentType(Problem.MEDIA_TYPE)
            .result(context.jsonMapper().toJsonString(problem.members(), Map.class));
      }
    }
  }
}
