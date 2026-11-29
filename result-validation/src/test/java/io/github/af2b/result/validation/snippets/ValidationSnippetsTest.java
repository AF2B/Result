package io.github.af2b.result.validation.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import io.github.af2b.result.validation.BeanValidation;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;

// The examples of the Javadoc, which shows the regions between "@start" and "@end".
class ValidationSnippetsTest {

  record Signup(@NotBlank String name) {}

  @Test
  void givesTheMessages() {
    try (var factory = Validation.buildDefaultValidatorFactory()) {
      var validator = factory.getValidator();
      var signup = new Signup(" ");
      // @start region="validate"
      Result<Signup, NonEmptyList<String>> checked =
          BeanValidation.validate(validator, signup)
              .mapError(violations -> violations.map(ConstraintViolation::getMessage));
      // @end
      assertEquals(Result.err(NonEmptyList.of("must not be blank")), checked);
    }
  }
}
