package io.github.af2b.result.javalin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import io.javalin.Javalin;
import io.javalin.http.BadRequestResponse;
import io.javalin.http.HttpResponseException;
import io.javalin.http.HttpStatus;
import io.javalin.http.RedirectResponse;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class JavalinResultsTest {

  record Member(String id, String plan) {}

  sealed interface MemberError {
    record NotFound(String id) implements MemberError {}

    record Enrolled(String id) implements MemberError {}
  }

  static final ErrorMapper<MemberError> ERRORS =
      error ->
          switch (error) {
            case MemberError.NotFound(var id) ->
                Problem.of(HttpStatus.NOT_FOUND, "No member " + id);
            case MemberError.Enrolled(var id) ->
                Problem.of(HttpStatus.CONFLICT, id + " is enrolled");
          };

  static Result<Member, MemberError> find(String id) {
    return "M-001".equals(id)
        ? Result.ok(new Member(id, "BASIC"))
        : Result.err(new MemberError.NotFound(id));
  }

  private static final ObjectMapper JSON = new ObjectMapper();
  private static Javalin app;
  private static HttpClient client;

  @BeforeAll
  static void start() {
    app =
        Javalin.create(
                config -> {
                  config.startup.showJavalinBanner = false;
                  config.routes.get(
                      "/members/{id}",
                      JavalinResults.handler(context -> find(context.pathParam("id")), ERRORS));
                  config.routes.post(
                      "/members",
                      JavalinResults.handler(
                          context -> {
                            context.status(HttpStatus.CREATED);
                            return Result.<Member, MemberError>ok(new Member("M-002", "GOLD"));
                          },
                          ERRORS));
                  config.routes.delete(
                      "/members/{id}",
                      JavalinResults.handler(
                          context -> find(context.pathParam("id")).map(member -> Unit.INSTANCE),
                          ERRORS));
                  config.routes.put(
                      "/members/{id}",
                      JavalinResults.handler(
                          context ->
                              Result.<Member, MemberError>err(
                                  new MemberError.Enrolled(context.pathParam("id"))),
                          ERRORS));
                  config.routes.get(
                      "/async/{id}",
                      JavalinResults.async(
                          context ->
                              CompletableFuture.supplyAsync(() -> find(context.pathParam("id"))),
                          ERRORS));
                  config.routes.get(
                      "/broken/handler",
                      JavalinResults.handler(
                          context -> {
                            throw new IOException("disk");
                          },
                          ERRORS));
                  config.routes.get(
                      "/broken/stage",
                      JavalinResults.async(
                          context -> CompletableFuture.failedFuture(new IOException("disk")),
                          ERRORS));
                  config.routes.get(
                      "/broken/no-stage", JavalinResults.async(context -> null, ERRORS));
                  config.routes.get(
                      "/broken/no-result",
                      JavalinResults.async(
                          context -> CompletableFuture.completedFuture(null), ERRORS));
                  config.routes.get(
                      "/broken/no-problem",
                      JavalinResults.handler(context -> Result.err("lost"), error -> null));
                  config.routes.get(
                      "/invalid/{id}",
                      JavalinResults.handler(
                          context -> Result.<Member, String>err(context.pathParam("id")),
                          id ->
                              Problem.of(HttpStatus.UNPROCESSABLE_CONTENT, "Invalid member")
                                  .withType(URI.create("https://members.test/invalid"))
                                  .withInstance(URI.create(instancePath(id)))
                                  .withProperty("fields", java.util.List.of("plan", "birthDate"))
                                  .withProperty("member", id)));
                  config.routes.get(
                      "/exceptions/{kind}",
                      JavalinResults.handler(
                          context ->
                              switch (context.pathParam("kind")) {
                                case "bad" -> Result.err(new BadRequestResponse("No plan GOLD"));
                                case "odd" -> Result.err(new HttpResponseException(599, "Odd"));
                                default -> Result.err(new IllegalStateException("secret"));
                              },
                          ErrorMapper.httpResponseExceptions()));
                  config.routes.exception(
                      Exception.class,
                      (exception, context) ->
                          context
                              .status(HttpStatus.INTERNAL_SERVER_ERROR)
                              .result(
                                  exception.getClass().getSimpleName()
                                      + ": "
                                      + exception.getMessage()));
                })
            .start(0);
    client = HttpClient.newHttpClient();
  }

  @AfterAll
  static void stop() {
    client.close();
    app.stop();
  }

  private static HttpResponse<String> send(String method, String path) throws Exception {
    var request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + app.port() + path))
            .method(method, HttpRequest.BodyPublishers.noBody())
            .build();
    return client.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private static String contentType(HttpResponse<String> response) {
    return response.headers().firstValue("Content-Type").orElse("");
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> json(HttpResponse<String> response) throws IOException {
    return JSON.readValue(response.body(), Map.class);
  }

  private static void assertProblem(
      HttpResponse<String> response, int status, String title, @Nullable String detail)
      throws IOException {
    assertEquals(status, response.statusCode());
    assertEquals("application/problem+json", contentType(response));
    var problem = new java.util.HashMap<String, Object>();
    problem.put("type", "about:blank");
    problem.put("title", title);
    problem.put("status", status);
    if (detail != null) {
      problem.put("detail", detail);
    }
    assertEquals(problem, json(response));
  }

  @Test
  void answersTheValueAsJson() throws Exception {
    var response = send("GET", "/members/M-001");
    assertEquals(200, response.statusCode());
    assertEquals("application/json", contentType(response));
    assertEquals(Map.of("id", "M-001", "plan", "BASIC"), json(response));
  }

  @Test
  void keepsTheStatusTheHandlerSets() throws Exception {
    var response = send("POST", "/members");
    assertEquals(201, response.statusCode());
    assertEquals(Map.of("id", "M-002", "plan", "GOLD"), json(response));
  }

  @Test
  void answersUnitWithNoContent() throws Exception {
    var response = send("DELETE", "/members/M-001");
    assertEquals(204, response.statusCode());
    assertEquals("", response.body());
    assertEquals(Optional.empty(), response.headers().firstValue("Content-Type"));
  }

  @Test
  void answersTheErrorAsAProblemDetail() throws Exception {
    assertProblem(send("GET", "/members/M-999"), 404, "Not Found", "No member M-999");
    assertProblem(send("PUT", "/members/M-001"), 409, "Conflict", "M-001 is enrolled");
    assertProblem(send("DELETE", "/members/M-999"), 404, "Not Found", "No member M-999");
  }

  @Test
  void answersAResultThatComesLater() throws Exception {
    var found = send("GET", "/async/M-001");
    assertEquals(200, found.statusCode());
    assertEquals(Map.of("id", "M-001", "plan", "BASIC"), json(found));
    assertProblem(send("GET", "/async/M-999"), 404, "Not Found", "No member M-999");
  }

  @Test
  void leavesUnexpectedFailuresToJavalin() throws Exception {
    assertEquals("IOException: disk", send("GET", "/broken/handler").body());
    assertEquals("IOException: disk", send("GET", "/broken/stage").body());
  }

  @Test
  void rejectsWhatTheHandlersMustGive() throws Exception {
    assertEquals("NullPointerException: stage", send("GET", "/broken/no-stage").body());
    assertEquals("NullPointerException: result", send("GET", "/broken/no-result").body());
    assertEquals("NullPointerException: problem", send("GET", "/broken/no-problem").body());
  }

  private static String instancePath(String id) {
    return "/invalid/" + id;
  }

  @Test
  void writesTheInstanceAndTheExtensionMembers() throws Exception {
    var response = send("GET", "/invalid/M-003");
    assertEquals(422, response.statusCode());
    assertEquals("application/problem+json", contentType(response));
    assertEquals(
        "{\"type\":\"https://members.test/invalid\",\"title\":\"Unprocessable Content\","
            + "\"status\":422,\"detail\":\"Invalid member\",\"instance\":\"/invalid/M-003\","
            + "\"fields\":[\"plan\",\"birthDate\"],\"member\":\"M-003\"}",
        response.body());
  }

  @Test
  void describesHttpResponseExceptions() throws Exception {
    assertProblem(send("GET", "/exceptions/bad"), 400, "Bad Request", "No plan GOLD");
    assertProblem(send("GET", "/exceptions/odd"), 599, "HTTP 599", "Odd");
    assertProblem(send("GET", "/exceptions/other"), 500, "Server Error", null);
  }

  @Test
  void theDefaultMapperHidesAnExceptionThatIsNotAnError() {
    assertEquals(
        Problem.of(HttpStatus.INTERNAL_SERVER_ERROR, null),
        ErrorMapper.httpResponseExceptions().toProblem(new RedirectResponse()));
  }

  @Test
  void theDefaultMapperDescribesTheErrorInAContext() {
    var mapper = ErrorMapper.httpResponseExceptions();
    var refused =
        mapper.toProblem(
            ErrorContext.of(new BadRequestResponse("No such plan"), "pricing").within("quoting"));
    assertEquals(Problem.of(HttpStatus.BAD_REQUEST, "No such plan"), refused);
    assertEquals(
        Problem.of(HttpStatus.INTERNAL_SERVER_ERROR, null),
        mapper.toProblem(ErrorContext.of("internal", "pricing")));
  }

  @Test
  void rejectsMissingArguments() {
    ResultHandler<String, String> handler = context -> Result.ok("a");
    AsyncResultHandler<String, String> async =
        context -> CompletableFuture.completedFuture(Result.ok("a"));
    ErrorMapper<Object> errors = ErrorMapper.httpResponseExceptions();
    assertThrows(NullPointerException.class, () -> JavalinResults.handler(null, errors));
    assertThrows(NullPointerException.class, () -> JavalinResults.handler(handler, null));
    assertThrows(NullPointerException.class, () -> JavalinResults.async(null, errors));
    assertThrows(NullPointerException.class, () -> JavalinResults.async(async, null));
    assertThrows(
        NullPointerException.class, () -> JavalinResults.answer(null, Result.ok("a"), errors));
  }
}
