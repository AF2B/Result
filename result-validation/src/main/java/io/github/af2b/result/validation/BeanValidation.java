package io.github.af2b.result.validation;

import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Comparator;
import java.util.Objects;

/**
 * Validates a bean with Jakarta Validation and gives a result instead of a set to inspect:
 *
 * {@snippet class=io.github.af2b.result.validation.snippets.ValidationSnippetsTest region=validate}
 *
 * <p>A validator reports its violations in no particular order. They are sorted by property path,
 * then by message, then by the class name of the constraint, so the same bean always gives the same
 * list, even when two constraints of one property share a message.
 *
 * @since 4
 */
public final class BeanValidation {

  private static final Comparator<ConstraintViolation<?>> STABLE_ORDER =
      Comparator.<ConstraintViolation<?>, String>comparing(
              violation -> violation.getPropertyPath().toString())
          .thenComparing(ConstraintViolation::getMessage)
          .thenComparing(violation ->
              violation.getConstraintDescriptor().getAnnotation().annotationType().getName());

  private BeanValidation() {}

  /**
   * Validates a bean against its constraints.
   *
   * @param validator the validator, usually the one of the application
   * @param bean the bean to validate
   * @param groups the groups to validate; none means the default group
   * @param <T> type of the bean
   * @return the same bean when it is valid, otherwise every violation, sorted
   */
  public static <T> Result<T, NonEmptyList<ConstraintViolation<T>>> validate(
      Validator validator, T bean, Class<?>... groups) {
    Objects.requireNonNull(validator, "validator");
    Objects.requireNonNull(bean, "bean");
    Objects.requireNonNull(groups, "groups");
    var violations = validator.validate(bean, groups).stream().sorted(STABLE_ORDER).toList();
    return NonEmptyList.<ConstraintViolation<T>>from(violations)
        .<Result<T, NonEmptyList<ConstraintViolation<T>>>>map(Result::err)
        .orElseGet(() -> Result.ok(bean));
  }
}
