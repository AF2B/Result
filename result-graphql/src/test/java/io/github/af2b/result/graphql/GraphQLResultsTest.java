package io.github.af2b.result.graphql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import graphql.ErrorType;
import graphql.ExecutionResult;
import graphql.GraphQL;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetcher;
import graphql.schema.DataFetchingEnvironment;
import graphql.schema.idl.RuntimeWiring;
import graphql.schema.idl.SchemaGenerator;
import graphql.schema.idl.SchemaParser;
import io.github.af2b.result.Result;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GraphQLResultsTest {

  private static final String SCHEMA =
      """
      type Query {
        plan(id: String!): String
        insurer: String
      }
      """;

  record NotFound(String id) {}

  private static Result<String, NotFound> findPlan(String id) {
    return id.equals("basic") ? Result.ok("Basic") : Result.err(new NotFound(id));
  }

  private static ExecutionResult run(String query, DataFetcher<?> plan) {
    var wiring =
        RuntimeWiring.newRuntimeWiring()
            .type(
                "Query",
                type -> type.dataFetcher("plan", plan).dataFetcher("insurer", env -> "Acme"))
            .build();
    var schema =
        new SchemaGenerator().makeExecutableSchema(new SchemaParser().parse(SCHEMA), wiring);
    return GraphQL.newGraphQL(schema).build().execute(query);
  }

  private static Object described(DataFetchingEnvironment env) {
    return GraphQLResults.toFetcherResult(
        env, findPlan(env.getArgument("id")), error -> "No plan " + error.id() + " at 100%");
  }

  @Test
  void answersTheValue() {
    var answer = run("{ plan(id: \"basic\") }", GraphQLResultsTest::described);
    assertEquals(Map.of("plan", "Basic"), answer.getData());
    assertEquals(List.of(), answer.getErrors());
  }

  @Test
  void answersTheErrorAtTheField() {
    var answer = run("{ plan(id: \"gold\") insurer }", GraphQLResultsTest::described);
    Map<String, Object> data = answer.getData();
    assertNull(data.get("plan"));
    assertEquals("Acme", data.get("insurer"));
    GraphQLError error = answer.getErrors().getFirst();
    assertEquals("No plan gold at 100%", error.getMessage());
    assertEquals(List.of("plan"), error.getPath());
    assertEquals(ErrorType.DataFetchingException, error.getErrorType());
    assertEquals(1, error.getLocations().getFirst().getLine());
  }

  @Test
  void usesTheErrorGiven() {
    var error = GraphqlErrorBuilder.newError().message("gone").build();
    var outcome =
        GraphQLResults.toFetcherResult(Result.<String, NotFound>err(new NotFound("x")), e -> error);
    assertNull(outcome.getData());
    assertEquals(List.of(error), outcome.getErrors());
    var success = GraphQLResults.toFetcherResult(Result.<String, NotFound>ok("a"), e -> error);
    assertEquals("a", success.getData());
    assertEquals(List.of(), success.getErrors());
  }

  @Test
  void rejectsNull() {
    Result<String, NotFound> failure = Result.err(new NotFound("x"));
    assertThrows(
        NullPointerException.class, () -> GraphQLResults.toFetcherResult(null, error -> null));
    assertThrows(NullPointerException.class, () -> GraphQLResults.toFetcherResult(failure, null));
    assertThrows(
        NullPointerException.class, () -> GraphQLResults.toFetcherResult(failure, error -> null));
    assertThrows(
        NullPointerException.class,
        () -> GraphQLResults.toFetcherResult(null, failure, error -> "x"));
    var answer =
        run(
            "{ plan(id: \"gold\") }",
            env -> GraphQLResults.toFetcherResult(env, findPlan("gold"), error -> null));
    assertEquals(
        "Exception while fetching data (/plan) : description",
        answer.getErrors().getFirst().getMessage());
    var noDescriber =
        run(
            "{ plan(id: \"gold\") }",
            env -> GraphQLResults.toFetcherResult(env, findPlan("gold"), null));
    assertEquals(
        "Exception while fetching data (/plan) : describe",
        noDescriber.getErrors().getFirst().getMessage());
  }
}
