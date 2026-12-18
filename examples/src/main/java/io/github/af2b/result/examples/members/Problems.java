package io.github.af2b.result.examples.members;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.spring.ProblemMapper;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/**
 * Says how each error answers a client, in one place. The title and the detail come in the language
 * of the client when {@code messages_<language>.properties} has them, and in English otherwise.
 */
@Configuration
class Problems {

  @Bean
  ProblemMapper<Object> problemMapper(MessageSource messages) {
    ProblemMapper<Object> byDeclaration = ProblemMapper.responseStatuses();
    ProblemMapper<Object> english =
        error ->
            ErrorContext.rootOf(error) instanceof MemberError expected
                ? problem(expected)
                : byDeclaration.toProblem(error);
    return english.localized(messages, Problems::arguments);
  }

  // The arguments of the detail message of an error, such as the identifier of the member.
  private static Object @Nullable [] arguments(Object error) {
    return switch (ErrorContext.rootOf(error)) {
      case MemberError.NotFound(var id) -> new Object[] {id};
      case MemberError.AlreadyEnrolled(var id) -> new Object[] {id};
      default -> null;
    };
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
