package io.github.af2b.result.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BeanValidationTest {

  private static final String BLANK = " ";
  private static final int NEGATIVE = -1;

  interface Strict {}

  record Signup(
      @NotBlank String name, @Min(0) int age, @NotBlank(groups = Strict.class) String city) {}

  private static ValidatorFactory factory;
  private static Validator validator;

  @BeforeAll
  static void startValidator() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void stopValidator() {
    factory.close();
  }

  private static <T> List<String> paths(Result<T, NonEmptyList<ConstraintViolation<T>>> result) {
    return result.fold(
        valid -> List.<String>of(),
        violations -> violations.map(violation -> violation.getPropertyPath().toString()).toList());
  }

  @Test
  void keepsAValidBean() {
    var signup = new Signup("Ana", 30, BLANK);
    assertEquals(Result.ok(signup), BeanValidation.validate(validator, signup));
  }

  @Test
  void reportsEveryViolationInPathOrder() {
    var signup = new Signup(BLANK, NEGATIVE, BLANK);
    assertEquals(List.of("age", "name"), paths(BeanValidation.validate(validator, signup)));
  }

  @Test
  void sortsViolationsOfOnePathByMessage() {
    record Code(
        @jakarta.validation.constraints.Size(min = 3)
            @jakarta.validation.constraints.Pattern(regexp = "[0-9]+")
            String value) {}
    var messages =
        BeanValidation.validate(validator, new Code("x"))
            .fold(
                valid -> List.<String>of(),
                violations -> violations.map(ConstraintViolation::getMessage).toList());
    assertEquals(messages.stream().sorted().toList(), messages);
    assertEquals(2, messages.size());
  }

  // The set of violations comes in an order of its own: the constraints that share a message sort
  // by their class name, whatever that order is.
  @Test
  void sortsConstraintsThatShareAMessageByTheirClass() {
    record Code(
        @jakarta.validation.constraints.Size(min = 3, message = "invalid code")
            @jakarta.validation.constraints.Pattern(regexp = "[0-9]+", message = "invalid code")
            @jakarta.validation.constraints.Email(message = "invalid code")
            String value) {}
    var constraints =
        BeanValidation.validate(validator, new Code("x"))
            .fold(
                valid -> List.<String>of(),
                violations ->
                    violations
                        .map(violation ->
                            violation
                                .getConstraintDescriptor()
                                .getAnnotation()
                                .annotationType()
                                .getSimpleName())
                        .toList());
    assertEquals(List.of("Email", "Pattern", "Size"), constraints);
  }

  // By message alone, "must be greater..." of beta would come before "must not be blank" of alpha.
  @Test
  void pathsComeBeforeMessages() {
    record Pair(@NotBlank String alpha, @Min(0) int beta) {}
    assertEquals(
        List.of("alpha", "beta"),
        paths(BeanValidation.validate(validator, new Pair(BLANK, NEGATIVE))));
  }

  @Test
  void validatesTheGivenGroups() {
    var signup = new Signup("Ana", 30, BLANK);
    assertEquals(List.of("city"), paths(BeanValidation.validate(validator, signup, Strict.class)));
  }

  @Test
  void rejectsNull() {
    var signup = new Signup("Ana", 30, BLANK);
    assertThrows(NullPointerException.class, () -> BeanValidation.validate(null, signup));
    assertThrows(NullPointerException.class, () -> BeanValidation.validate(validator, null));
    assertThrows(
        NullPointerException.class,
        () -> BeanValidation.validate(validator, signup, (Class<?>[]) null));
  }
}
