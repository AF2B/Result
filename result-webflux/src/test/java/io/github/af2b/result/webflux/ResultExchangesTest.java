package io.github.af2b.result.webflux;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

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

  private final AtomicBoolean released = new AtomicBoolean();

  // A client whose every request gets the same response, and which notes whether the body was
  // consumed.
  private WebClient answering(HttpStatus status, @Nullable MediaType type, String body) {
    return WebClient.builder()
        .exchangeFunction(request -> Mono.just(response(status, type, body)))
        .build();
  }

  private ClientResponse response(HttpStatus status, @Nullable MediaType type, String body) {
    var response = ClientResponse.create(status);
    if (type != null) {
      response.header(HttpHeaders.CONTENT_TYPE, type.toString());
    }
    Flux<DataBuffer> bytes =
        body.isEmpty()
            ? Flux.empty()
            : Flux.just(
                DefaultDataBufferFactory.sharedInstance.wrap(
                    body.getBytes(StandardCharsets.UTF_8)));
    return response.body(bytes.doFinally(signal -> released.set(true))).build();
  }

  private <T> Result<T, MemberError> member(WebClient client, Class<T> type) {
    return client.get().uri(URL).exchangeToMono(ResultExchanges.toResult(type, READER)).block();
  }

  private ProblemDetail problemOf(HttpStatus status, @Nullable MediaType type, String body) {
    var result =
        answering(status, type, body)
            .get()
            .uri(URL)
            .exchangeToMono(
                ResultExchanges.<String, ProblemDetail>toResult(
                    String.class, ProblemReader.problemDetails()))
            .block();
    return switch (result) {
      case Result.Ok<String, ProblemDetail>(var value) -> throw new AssertionError(value);
      case Result.Err<String, ProblemDetail>(var problem) -> problem;
      case null -> throw new AssertionError("no result");
    };
  }

  @Test
  void readsTheBodyOfASuccessAsTheValue() {
    var client =
        answering(
            HttpStatus.OK, MediaType.APPLICATION_JSON, "{\"id\":\"M-001\",\"plan\":\"BASIC\"}");
    assertEquals(Result.ok(new Member("M-001", "BASIC")), member(client, Member.class));
  }

  @Test
  void readsAGenericValue() {
    var client =
        answering(
            HttpStatus.OK, MediaType.APPLICATION_JSON, "[{\"id\":\"M-001\",\"plan\":\"BASIC\"}]");
    Result<List<Member>, MemberError> members =
        client
            .get()
            .uri(URL)
            .exchangeToMono(
                ResultExchanges.toResult(new ParameterizedTypeReference<List<Member>>() {}, READER))
            .block();
    assertEquals(Result.ok(List.of(new Member("M-001", "BASIC"))), members);
  }

  @Test
  void readsAnyTwoHundredStatusAsASuccess() {
    var client =
        answering(
            HttpStatus.CREATED, MediaType.APPLICATION_JSON, "{\"id\":\"M-002\",\"plan\":\"GOLD\"}");
    assertEquals(Result.ok(new Member("M-002", "GOLD")), member(client, Member.class));
  }

  @Test
  void readsUnitAndReleasesTheBody() {
    var client = answering(HttpStatus.OK, MediaType.APPLICATION_JSON, "{\"ignored\":true}");
    Result<Unit, MemberError> done =
        client
            .get()
            .uri(URL)
            .exchangeToMono(
                ResultExchanges.toResult(new ParameterizedTypeReference<Unit>() {}, READER))
            .block();
    assertEquals(Result.ok(Unit.INSTANCE), done);
    assertTrue(released.get());
  }

  @Test
  void readsUnitWithoutABody() {
    assertEquals(
        Result.ok(Unit.INSTANCE), member(answering(HttpStatus.NO_CONTENT, null, ""), Unit.class));
  }

  @Test
  void aSuccessWithoutABodyIsAMistake() {
    var client = answering(HttpStatus.OK, MediaType.APPLICATION_JSON, "");
    var thrown = assertThrows(IllegalStateException.class, () -> member(client, Member.class));
    assertEquals("A 200 OK response has no body: read its value as Unit.", thrown.getMessage());
  }

  @Test
  void readsAProblemDetailAsTheError() {
    var client =
        answering(
            HttpStatus.NOT_FOUND,
            MediaType.APPLICATION_PROBLEM_JSON,
            "{\"status\":404,\"title\":\"Not Found\",\"detail\":\"No member M-001\"}");
    assertEquals(
        Result.err(new MemberError.NotFound("No member M-001")), member(client, Member.class));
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
  void ignoresStandardMembersOfTheWrongType() {
    var problem =
        problemOf(
            HttpStatus.BAD_REQUEST,
            MediaType.APPLICATION_PROBLEM_JSON,
            "{\"type\":7,\"title\":false,\"status\":\"500\",\"detail\":[],"
                + "\"instance\":\"not a uri\",\"code\":null}");
    assertEquals(null, problem.getType());
    assertEquals("Bad Request", problem.getTitle());
    assertEquals(400, problem.getStatus());
    assertEquals(null, problem.getDetail());
    assertEquals(null, problem.getInstance());
    assertTrue(problem.getProperties().containsKey("code"));
  }

  @Test
  void aTypeThatIsNotAUriIsIgnored() {
    var problem =
        problemOf(HttpStatus.BAD_REQUEST, MediaType.APPLICATION_PROBLEM_JSON, "{\"type\":\"a b\"}");
    assertEquals(null, problem.getType());
  }

  @Test
  void keepsTheStatusTheProblemGives() {
    var problem =
        problemOf(HttpStatus.BAD_GATEWAY, MediaType.APPLICATION_PROBLEM_JSON, "{\"status\":503}");
    assertEquals(503, problem.getStatus());
  }

  @Test
  void aStatusThatIsNotAnHttpStatusCodeGivesWayToTheStatusOfTheResponse() {
    for (var body :
        List.of(
            "{\"status\":0}",
            "{\"status\":-404}",
            "{\"status\":1000}",
            "{\"status\":404.5}",
            "{\"status\":4294967700}")) {
      var problem = problemOf(HttpStatus.BAD_GATEWAY, MediaType.APPLICATION_PROBLEM_JSON, body);
      assertEquals(502, problem.getStatus(), body);
    }
  }

  @Test
  void keepsTheBoundsOfTheStatusCodes() {
    assertEquals(
        100,
        problemOf(HttpStatus.BAD_GATEWAY, MediaType.APPLICATION_PROBLEM_JSON, "{\"status\":100}")
            .getStatus());
    assertEquals(
        999,
        problemOf(HttpStatus.BAD_GATEWAY, MediaType.APPLICATION_PROBLEM_JSON, "{\"status\":999}")
            .getStatus());
  }

  @Test
  void aBodyThatIsNotJsonGivesTheProblemOfTheStatusAndIsReleased() {
    var problem = problemOf(HttpStatus.SERVICE_UNAVAILABLE, MediaType.TEXT_HTML, "<h1>Down</h1>");
    assertEquals(503, problem.getStatus());
    assertEquals(null, problem.getDetail());
    assertTrue(released.get());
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
  void noBodyGivesTheProblemOfTheStatus() {
    assertEquals(401, problemOf(HttpStatus.UNAUTHORIZED, null, "").getStatus());
  }

  @Test
  void anEmptyJsonBodyGivesTheProblemOfTheStatus() {
    assertEquals(
        403, problemOf(HttpStatus.FORBIDDEN, MediaType.APPLICATION_PROBLEM_JSON, "").getStatus());
  }

  @Test
  void aRedirectionIsNotASuccess() {
    assertEquals(304, problemOf(HttpStatus.NOT_MODIFIED, null, "").getStatus());
  }

  @Test
  void theReaderMustGiveAnError() {
    var client = answering(HttpStatus.NOT_FOUND, null, "");
    var thrown =
        assertThrows(
            NullPointerException.class,
            () ->
                client
                    .get()
                    .uri(URL)
                    .exchangeToMono(
                        ResultExchanges.<Member, String>toResult(Member.class, problem -> null))
                    .block());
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
