package io.github.af2b.result.spring.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import io.github.af2b.result.Result;
import io.github.af2b.result.spring.ProblemReader;
import io.github.af2b.result.spring.ResultExchanges;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class ClientSnippetsTest {

  record Member(String id, String plan) {}

  sealed interface MemberError {
    record NotFound(String id) implements MemberError {}

    record Unavailable(int status) implements MemberError {}
  }

  // @start region="reader"
  static MemberError memberError(String id, ProblemDetail problem) {
    return problem.getStatus() == HttpStatus.NOT_FOUND.value()
        ? new MemberError.NotFound(id)
        : new MemberError.Unavailable(problem.getStatus());
  }

  // @end

  @Test
  void exchange() {
    var builder = RestClient.builder().baseUrl("http://members.test");
    var server = MockRestServiceServer.bindTo(builder).build();
    server
        .expect(request -> {})
        .andRespond(
            withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body("{\"status\":404,\"detail\":\"No member M-999\"}"));
    RestClient members = builder.build();
    String id = "M-999";
    // @start region="exchange"
    ProblemReader<MemberError> errors = problem -> memberError(id, problem);
    Result<Member, MemberError> member =
        members
            .get()
            .uri("/members/{id}", id)
            .exchange(ResultExchanges.toResult(Member.class, errors));
    // member is Err[NotFound[id=M-999]]
    // @end
    assertEquals(Result.err(new MemberError.NotFound("M-999")), member);
  }
}
