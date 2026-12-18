package io.github.af2b.result.webflux.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.webflux.ProblemReader;
import io.github.af2b.result.webflux.ResultExchanges;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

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
    WebClient members =
        WebClient.builder()
            .exchangeFunction(request ->
                Mono.just(
                    ClientResponse.create(HttpStatus.NOT_FOUND)
                        .header(HttpHeaders.CONTENT_TYPE, "application/problem+json")
                        .body("{\"status\":404,\"detail\":\"No member M-999\"}")
                        .build()))
            .build();
    String id = "M-999";
    // @start region="exchange"
    ProblemReader<MemberError> errors = problem -> memberError(id, problem);
    Mono<Result<Member, MemberError>> member =
        members
            .get()
            .uri("/members/{id}", id)
            .exchangeToMono(ResultExchanges.toResult(Member.class, errors));
    // member emits Err[NotFound[id=M-999]]
    // @end
    assertEquals(Result.err(new MemberError.NotFound("M-999")), member.block());
  }
}
