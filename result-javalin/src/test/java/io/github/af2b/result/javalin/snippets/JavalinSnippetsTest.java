package io.github.af2b.result.javalin.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.javalin.ErrorMapper;
import io.github.af2b.result.javalin.JavalinResults;
import io.github.af2b.result.javalin.Problem;
import io.javalin.Javalin;
import io.javalin.http.HttpStatus;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class JavalinSnippetsTest {

  record Order(String id) {}

  sealed interface OrderError {
    record NotFound() implements OrderError {}

    record Closed() implements OrderError {}
  }

  static Result<Order, OrderError> find(String id) {
    return Result.ok(new Order(id));
  }

  // @start region="mapper"
  ErrorMapper<OrderError> errors =
      error ->
          switch (error) {
            case OrderError.NotFound() -> Problem.of(HttpStatus.NOT_FOUND, null);
            case OrderError.Closed() -> Problem.of(HttpStatus.CONFLICT, "The order is closed.");
          };

  // @end

  @Test
  void theExamplesAnswerAsDocumented() throws Exception {
    assertEquals(409, errors.toProblem(new OrderError.Closed()).status());
    // @start region="routes"
    var app =
        Javalin.create(config -> {
          config.routes.get(
              "/orders/{id}",
              JavalinResults.handler(context -> find(context.pathParam("id")), errors));
        });
    // @end
    app.start(0);
    try (var client = HttpClient.newHttpClient()) {
      var request =
          HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + "/orders/A-1"))
              .build();
      assertEquals(
          "{\"id\":\"A-1\"}", client.send(request, HttpResponse.BodyHandlers.ofString()).body());
    } finally {
      app.stop();
    }
  }
}
