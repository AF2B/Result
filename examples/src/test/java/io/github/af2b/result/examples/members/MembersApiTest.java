package io.github.af2b.result.examples.members;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.json.JsonMapper;

/** Calls the API over HTTP. The guide of Spring Boot shows these requests and answers. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MembersApiTest {

  private static final String PROBLEM = "application/problem+json";

  private final HttpClient client = HttpClient.newHttpClient();

  @LocalServerPort private int port;

  @Autowired private JsonMapper json;

  private HttpResponse<String> send(String method, String path, String body)
      throws IOException, InterruptedException {
    return client.send(request(method, path, body).build(), BodyHandlers.ofString());
  }

  private HttpRequest.Builder request(String method, String path, String body) {
    return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
        .header("Content-Type", "application/json")
        .method(method, BodyPublishers.ofString(body));
  }

  private HttpResponse<String> sendInPortuguese(String method, String path, String body)
      throws IOException, InterruptedException {
    var request = request(method, path, body).header("Accept-Language", "pt-BR").build();
    return client.send(request, BodyHandlers.ofString());
  }

  private void assertAnswer(int status, String body, HttpResponse<String> answer) {
    assertEquals(status, answer.statusCode());
    assertEquals(json.readTree(body), json.readTree(answer.body()));
  }

  private void assertProblem(int status, String body, HttpResponse<String> answer) {
    assertAnswer(status, body, answer);
    assertTrue(answer.headers().firstValue("Content-Type").orElseThrow().startsWith(PROBLEM));
  }

  @Test
  void enrollsFindsAndRemovesAMember() throws Exception {
    var enrollment =
        """
        {"id": "M-001", "plan": "BASIC", "startsOn": "2026-12-01"}
        """;
    assertAnswer(201, enrollment, send("POST", "/members", enrollment));
    assertAnswer(200, enrollment, send("GET", "/members/M-001", ""));

    var twice =
        """
        {
          "detail": "M-001 is already enrolled",
          "status": 409,
          "title": "Conflict"
        }
        """;
    assertProblem(409, twice, send("POST", "/members", enrollment));

    var removed = send("DELETE", "/members/M-001", "");
    assertEquals(204, removed.statusCode());
    assertEquals("", removed.body());
  }

  @Test
  void answersAProblemForAMissingMember() throws Exception {
    var missing =
        """
        {
          "detail": "No member M-999",
          "status": 404,
          "title": "Not Found"
        }
        """;
    assertProblem(404, missing, send("GET", "/members/M-999", ""));
    assertEquals(404, send("DELETE", "/members/M-999", "").statusCode());
  }

  @Test
  void answersInTheLanguageOfTheClient() throws Exception {
    var missing =
        """
        {
          "detail": "Não há membro M-999.",
          "status": 404,
          "title": "Membro não encontrado"
        }
        """;
    assertProblem(404, missing, sendInPortuguese("GET", "/members/M-999", ""));

    var enrollment =
        """
        {"plan": "GOLD", "startsOn": "soon"}
        """;
    var rejected =
        """
        {
          "detail": "Os dados da inscrição não são válidos.",
          "status": 400,
          "title": "Inscrição inválida",
          "violations": ["id is required", "no plan GOLD", "soon is not a date"]
        }
        """;
    assertProblem(400, rejected, sendInPortuguese("POST", "/members", enrollment));
  }

  @Test
  void aBlankFieldIsMissing() throws Exception {
    var enrollment =
        """
        {"id": " ", "plan": "", "startsOn": "2026-12-01"}
        """;
    var rejected =
        """
        {
          "detail": "Invalid enrollment",
          "status": 400,
          "title": "Bad Request",
          "violations": ["id is required", "plan is required"]
        }
        """;
    assertProblem(400, rejected, send("POST", "/members", enrollment));
  }

  @Test
  void reportsEveryInvalidFieldAtOnce() throws Exception {
    var enrollment =
        """
        {"plan": "GOLD", "startsOn": "soon"}
        """;
    var rejected =
        """
        {
          "detail": "Invalid enrollment",
          "status": 400,
          "title": "Bad Request",
          "violations": ["id is required", "no plan GOLD", "soon is not a date"]
        }
        """;
    assertProblem(400, rejected, send("POST", "/members", enrollment));
  }
}
