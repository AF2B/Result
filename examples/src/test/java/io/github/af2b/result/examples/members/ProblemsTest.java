package io.github.af2b.result.examples.members;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.spring.ProblemMapper;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** The mapper of the application on its own, without a server. */
class ProblemsTest {

  private final ProblemMapper<Object> problems =
      new Problems().problemMapper(new StaticMessageSource());

  private int status(Object error) {
    return problems.toProblem(error).getStatus();
  }

  @Test
  void describesAMemberErrorInsideAContext() {
    var error =
        new ErrorContext<>(new MemberError.NotFound("M-404"), NonEmptyList.of("removing a member"));
    assertEquals(HttpStatus.NOT_FOUND.value(), status(error));
    assertEquals("No member M-404", problems.toProblem(error).getDetail());
  }

  @Test
  void describesOtherErrorsByTheirOwnStatus() {
    assertEquals(
        HttpStatus.SERVICE_UNAVAILABLE.value(),
        status(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE)));
    assertEquals(HttpStatus.INTERNAL_SERVER_ERROR.value(), status("internal"));
  }
}
