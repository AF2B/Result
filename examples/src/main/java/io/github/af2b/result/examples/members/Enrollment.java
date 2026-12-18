package io.github.af2b.result.examples.members;

import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A request to enroll a member, as the client sent it.
 *
 * @param id the identifier of the member
 * @param plan the plan
 * @param startsOn the first day of coverage, such as {@code 2026-12-01}
 */
public record Enrollment(@Nullable String id, @Nullable String plan, @Nullable String startsOn) {

  private static final Set<String> PLANS = Set.of("BASIC", "PREMIUM");

  /**
   * Checks every field.
   *
   * @return the member, or every violation
   */
  public Result<Member, NonEmptyList<Violation>> check() {
    return Result.zipAll(
        required("id", id),
        required("plan", plan).filter(PLANS::contains, Violation.UnknownPlan::new),
        required("startsOn", startsOn).flatMap(Enrollment::date),
        Member::new);
  }

  private static Result<String, Violation> required(String field, @Nullable String value) {
    // A blank field is as missing as an absent one.
    return Result.<String, Violation>ofNullable(value, () -> new Violation.Missing(field))
        .filter(text -> !text.isBlank(), blank -> new Violation.Missing(field));
  }

  private static Result<LocalDate, Violation> date(String text) {
    return Result.attempt(DateTimeParseException.class, () -> LocalDate.parse(text))
        .mapError(thrown -> new Violation.NotADate(text));
  }
}
