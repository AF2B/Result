package io.github.af2b.result.spring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class ResultExchangesTest {

  private static final String URL = "http://members.test/members/M-001";

  record Member(String id, String plan) {}

  sealed interface MemberError {
    record NotFound(String detail) implements MemberError {}

    record Other(int status) implements MemberError {}
  }

  private static final ProblemReader<MemberError> READER =
      problem ->
          problem.getStatus() == HttpStatus.NOT_FOUND.value()
              ? new MemberError.NotFound(String.valueOf(problem.getDetail()))
              : new MemberError.Other(problem.getStatus());

  private MockRestServiceServer server;
  private RestClient client;

  @BeforeEach
  void start() {
    var builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    client = builder.build();
  }

  private void answer(HttpStatus status, MediaType type, String body) {
    var response = withStatus(status).body(body);
    server
        .expect(request -> assertEquals(URL, request.getURI().toString()))
        .andRespond(type == null ? response : response.contentType(type));
  }

  private <T> Result<T, MemberError> member(Class<T> type) {
    return client.get().uri(URL).exchange(ResultExchanges.toResult(type, READER));
  }

  private ProblemDetail problemOf(HttpStatus status, MediaType type, String body) {
    answer(status, type, body);
    return switch (client
        .get()
        .uri(URL)
        .exchange(
            ResultExchanges.<String, ProblemDetail>toResult(
                String.class, ProblemReader.problemDetails()))) {
      case Result.Ok<String, ProblemDetail>(var value) -> throw new AssertionError(value);
      case Result.Err<String, ProblemDetail>(var problem) -> problem;
    };
  }

  @Test
  void readsTheBodyOfASuccessAsTheValue() {
    answer(HttpStatus.OK, MediaType.APPLICATION_JSON, "{\"id\":\"M-001\",\"plan\":\"BASIC\"}");
    assertEquals(Result.ok(new Member("M-001", "BASIC")), member(Member.class));
  }

  @Test
  void readsAGenericValue() {
    answer(HttpStatus.OK, MediaType.APPLICATION_JSON, "[{\"id\":\"M-001\",\"plan\":\"BASIC\"}]");
    Result<List<Member>, MemberError> members =
        client
            .get()
            .uri(URL)
            .exchange(ResultExchanges.toResult(new ParameterizedTypeReference<>() {}, READER));
    assertEquals(Result.ok(List.of(new Member("M-001", "BASIC"))), members);
  }

  @Test
  void readsAnyTwoHundredStatusAsASuccess() {
    answer(HttpStatus.CREATED, MediaType.APPLICATION_JSON, "{\"id\":\"M-002\",\"plan\":\"GOLD\"}");
    assertEquals(Result.ok(new Member("M-002", "GOLD")), member(Member.class));
  }

  @Test
  void readsUnitWithoutABody() {
    answer(HttpStatus.NO_CONTENT, null, "");
    assertEquals(Result.ok(Unit.INSTANCE), member(Unit.class));
  }

  @Test
  void readsUnitWhateverTheBody() {
    answer(HttpStatus.OK, MediaType.APPLICATION_JSON, "{\"ignored\":true}");
    Result<Unit, MemberError> done =
        client
            .get()
            .uri(URL)
            .exchange(ResultExchanges.toResult(new ParameterizedTypeReference<Unit>() {}, READER));
    assertEquals(Result.ok(Unit.INSTANCE), done);
  }

  @Test
  void aSuccessWithoutABodyIsAMistake() {
    answer(HttpStatus.OK, MediaType.APPLICATION_JSON, "");
    var thrown = assertThrows(IllegalStateException.class, () -> member(Member.class));
    assertEquals("A 200 OK response has no body: read its value as Unit.", thrown.getMessage());
  }

  @Test
  void readsAProblemDetailAsTheError() {
    answer(
        HttpStatus.NOT_FOUND,
        MediaType.APPLICATION_PROBLEM_JSON,
        "{\"status\":404,\"title\":\"Not Found\",\"detail\":\"No member M-001\"}");
    assertEquals(Result.err(new MemberError.NotFound("No member M-001")), member(Member.class));
  }

  @Test
  void readsTheWholeProblem() {
    var problem =
        problemOf(
            HttpStatus.CONFLICT,
            MediaType.APPLICATION_PROBLEM_JSON,
            "{\"type\":\"https://members.test/enrolled\",\"status\":409,\"title\":\"Enrolled\","
                + "\"detail\":\"M-001 is enrolled\",\"instance\":\"/members/M-001\","
                + "\"plan\":\"BASIC\"}");
    assertEquals("https://members.test/enrolled", problem.getType().toString());
    assertEquals(409, problem.getStatus());
    assertEquals("Enrolled", problem.getTitle());
    assertEquals("M-001 is enrolled", problem.getDetail());
    assertEquals("/members/M-001", String.valueOf(problem.getInstance()));
    assertEquals("BASIC", problem.getProperties().get("plan"));
  }

  @Test
  void readsAProblemSentAsPlainJson() {
    var problem =
        problemOf(HttpStatus.BAD_REQUEST, MediaType.APPLICATION_JSON, "{\"detail\":\"Bad plan\"}");
    assertEquals("Bad plan", problem.getDetail());
    assertEquals(400, problem.getStatus());
  }

  @Test
  void readsAProblemOfAnotherJsonType() {
    var problem =
        problemOf(
            HttpStatus.BAD_REQUEST,
            MediaType.parseMediaType("application/vnd.members+json"),
            "{\"detail\":\"Bad plan\"}");
    assertEquals("Bad plan", problem.getDetail());
  }

  @Test
  void keepsTheStatusTheProblemGives() {
    var problem =
        problemOf(HttpStatus.BAD_GATEWAY, MediaType.APPLICATION_PROBLEM_JSON, "{\"status\":503}");
    assertEquals(503, problem.getStatus());
  }

  @Test
  void aStatusThatIsNotAnHttpStatusCodeGivesWayToTheStatusOfTheResponse() {
    for (var body : List.of("{\"status\":0}", "{\"status\":-404}", "{\"status\":1000}")) {
      server.reset();
      var problem = problemOf(HttpStatus.BAD_GATEWAY, MediaType.APPLICATION_PROBLEM_JSON, body);
      assertEquals(502, problem.getStatus(), body);
    }
  }

  @Test
  void keepsTheBoundsOfTheStatusCodes() {
    for (var status : List.of(100, 999)) {
      server.reset();
      var body = "{\"status\":" + status + "}";
      var problem = problemOf(HttpStatus.BAD_GATEWAY, MediaType.APPLICATION_PROBLEM_JSON, body);
      assertEquals(status, problem.getStatus(), body);
    }
  }

  @Test
  void aBodyThatIsNotJsonGivesTheProblemOfTheStatus() {
    var problem = problemOf(HttpStatus.SERVICE_UNAVAILABLE, MediaType.TEXT_HTML, "<h1>Down</h1>");
    assertEquals(503, problem.getStatus());
    assertEquals(null, problem.getDetail());
  }

  @Test
  void noBodyGivesTheProblemOfTheStatus() {
    var problem = problemOf(HttpStatus.UNAUTHORIZED, null, "");
    assertEquals(401, problem.getStatus());
  }

  @Test
  void anEmptyJsonBodyGivesTheProblemOfTheStatus() {
    var problem = problemOf(HttpStatus.FORBIDDEN, MediaType.APPLICATION_PROBLEM_JSON, "");
    assertEquals(403, problem.getStatus());
  }

  @Test
  void aTruncatedJsonBodyGivesTheProblemOfTheStatus() {
    var truncated =
        problemOf(HttpStatus.BAD_GATEWAY, MediaType.APPLICATION_JSON, "{\"detail\":\"Bad");
    assertEquals(502, truncated.getStatus());
    assertEquals(null, truncated.getDetail());
  }

  @Test
  void aJsonBodyThatIsNotAnObjectGivesTheProblemOfTheStatus() {
    var array = problemOf(HttpStatus.BAD_GATEWAY, MediaType.APPLICATION_PROBLEM_JSON, "[1, 2]");
    assertEquals(502, array.getStatus());
    assertEquals(null, array.getDetail());
  }

  @Test
  void aBodyThatBreaksWhileItIsReadStillFails() {
    var broken =
        new InputStream() {
          @Override
          public int read() throws IOException {
            throw new IOException("connection reset");
          }

          @Override
          public int read(byte[] buffer, int offset, int length) throws IOException {
            throw new IOException("connection reset");
          }
        };
    server
        .expect(request -> assertEquals(URL, request.getURI().toString()))
        .andRespond(request -> {
          var response = new MockClientHttpResponse(broken, HttpStatus.BAD_GATEWAY);
          response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
          return response;
        });
    var thrown = assertThrows(RestClientException.class, () -> member(String.class));
    assertInstanceOf(IOException.class, thrown.getCause());
  }

  @Test
  void aRedirectionIsNotASuccess() {
    var problem = problemOf(HttpStatus.NOT_MODIFIED, null, "");
    assertEquals(304, problem.getStatus());
  }

  @Test
  void theReaderMustGiveAnError() {
    answer(HttpStatus.NOT_FOUND, null, "");
    var thrown =
        assertThrows(
            NullPointerException.class,
            () ->
                client
                    .get()
                    .uri(URL)
                    .exchange(ResultExchanges.<Member, String>toResult(Member.class, p -> null)));
    assertEquals("error", thrown.getMessage());
  }

  @Test
  void problemDetailsKeepsTheProblem() {
    var problem = ProblemDetail.forStatus(HttpStatus.GONE);
    assertSame(problem, ProblemReader.problemDetails().toError(problem));
  }

  @Test
  void rejectsMissingArguments() {
    assertThrows(
        NullPointerException.class, () -> ResultExchanges.toResult((Class<String>) null, READER));
    assertThrows(NullPointerException.class, () -> ResultExchanges.toResult(String.class, null));
    assertThrows(
        NullPointerException.class,
        () -> ResultExchanges.toResult((ParameterizedTypeReference<String>) null, READER));
    assertThrows(
        NullPointerException.class,
        () -> ResultExchanges.toResult(new ParameterizedTypeReference<String>() {}, null));
  }
}
