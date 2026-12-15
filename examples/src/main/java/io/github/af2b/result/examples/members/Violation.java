package io.github.af2b.result.examples.members;

/** Why a field of an enrollment is rejected. */
public sealed interface Violation {

  /**
   * The field has no value.
   *
   * @param field the field
   */
  record Missing(String field) implements Violation {}

  /**
   * The contract does not offer the plan.
   *
   * @param plan the plan
   */
  record UnknownPlan(String plan) implements Violation {}

  /**
   * The text is not a date such as {@code 2026-12-01}.
   *
   * @param text the text
   */
  record NotADate(String text) implements Violation {}
}
