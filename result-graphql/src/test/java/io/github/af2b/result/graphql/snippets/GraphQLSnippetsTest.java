package io.github.af2b.result.graphql.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import graphql.GraphQL;
import graphql.schema.DataFetcher;
import graphql.schema.idl.RuntimeWiring;
import graphql.schema.idl.SchemaGenerator;
import graphql.schema.idl.SchemaParser;
import io.github.af2b.result.Result;
import io.github.af2b.result.graphql.GraphQLResults;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class GraphQLSnippetsTest {

  record NotFound(String id) {}

  private static Result<String, NotFound> findPlan(String id) {
    return Result.err(new NotFound(id));
  }

  @Test
  void fetcher() {
    // @start region="fetcher"
    DataFetcher<?> plan =
        environment ->
            GraphQLResults.toFetcherResult(
                environment,
                findPlan(environment.getArgument("id")),
                error -> "No plan " + error.id());
    // @end
    var wiring =
        RuntimeWiring.newRuntimeWiring()
            .type("Query", type -> type.dataFetcher("plan", plan))
            .build();
    var schema =
        new SchemaGenerator()
            .makeExecutableSchema(
                new SchemaParser().parse("type Query { plan(id: String!): String }"), wiring);
    var answer = GraphQL.newGraphQL(schema).build().execute("{ plan(id: \"gold\") }");
    assertEquals("No plan gold", answer.getErrors().getFirst().getMessage());
  }
}
