package io.github.af2b.result.graphql;

import graphql.ErrorType;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.execution.DataFetcherResult;
import graphql.schema.DataFetchingEnvironment;
import io.github.af2b.result.Result;
import java.util.Objects;
import java.util.function.Function;

/**
 * Turns a result into the data or the error of a GraphQL field. An error leaves the field {@code
 * null} and adds an entry to the {@code errors} of the response, so the rest of the query still
 * answers:
 *
 * {@snippet class=io.github.af2b.result.graphql.snippets.GraphQLSnippetsTest region=fetcher}
 *
 * @since 7
 */
public final class GraphQLResults {

  // GraphqlErrorBuilder.message formats its text: the description goes in as an argument.
  private static final String VERBATIM = "%s";

  private GraphQLResults() {}

  /**
   * Builds the outcome of a field from a result and an error of your own making.
   *
   * @param result the result
   * @param toError builds the GraphQL error of an error
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the value as data, or no data and the error
   * @throws NullPointerException if an argument is {@code null} or the error maps to {@code null}
   */
  public static <T, E> DataFetcherResult<T> toFetcherResult(
      Result<? extends T, ? extends E> result,
      Function<? super E, ? extends GraphQLError> toError) {
    Objects.requireNonNull(result, "result");
    Objects.requireNonNull(toError, "toError");
    return switch (result) {
      case Result.Ok<? extends T, ? extends E>(var value) ->
          DataFetcherResult.<T>newResult().data(value).build();
      case Result.Err<? extends T, ? extends E>(var error) ->
          DataFetcherResult.<T>newResult()
              .error(Objects.requireNonNull(toError.apply(error), "GraphQL error"))
              .build();
    };
  }

  /**
   * Builds the outcome of a field from a result, describing an error at the path and location of
   * the field, classified as a data fetching error.
   *
   * @param environment the environment of the field
   * @param result the result
   * @param describe gives the message of an error; it reaches the client, so it must not carry
   *     internal or personal details
   * @param <T> type of the value
   * @param <E> type of the error
   * @return the value as data, or no data and the error
   * @throws NullPointerException if an argument is {@code null} or the description is {@code null}
   */
  public static <T, E> DataFetcherResult<T> toFetcherResult(
      DataFetchingEnvironment environment,
      Result<? extends T, ? extends E> result,
      Function<? super E, String> describe) {
    Objects.requireNonNull(environment, "environment");
    Objects.requireNonNull(describe, "describe");
    return toFetcherResult(
        result,
        error ->
            GraphqlErrorBuilder.newError(environment)
                .message(VERBATIM, Objects.requireNonNull(describe.apply(error), "description"))
                .errorType(ErrorType.DataFetchingException)
                .build());
  }
}
