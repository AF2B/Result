package io.github.af2b.result.examples.members;

import io.github.af2b.result.spring.ProblemMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/** Says how each error answers a client, in one place. */
@Configuration
class Problems {

  @Bean
  ProblemMapper<Object> problemMapper() {
    return error ->
        error instanceof MemberError expected
            ? problem(expected)
            : ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
  }

  private static ProblemDetail problem(MemberError error) {
    return switch (error) {
      case MemberError.NotFound(var id) ->
          ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No member " + id);
      case MemberError.AlreadyEnrolled(var id) ->
          ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, id + " is already enrolled");
      case MemberError.Rejected(var violations) -> {
        var problem =
            ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Invalid enrollment");
        problem.setProperty("violations", violations.map(Problems::message).toList());
        yield problem;
      }
    };
  }

  private static String message(Violation violation) {
    return switch (violation) {
      case Violation.Missing(var field) -> field + " is required";
      case Violation.UnknownPlan(var plan) -> "no plan " + plan;
      case Violation.NotADate(var text) -> text + " is not a date";
    };
  }
}
