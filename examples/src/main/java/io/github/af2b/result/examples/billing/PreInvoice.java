package io.github.af2b.result.examples.billing;

import io.github.af2b.result.NonEmptyList;

/**
 * The pre-invoice of a billing period, checked before the invoice is issued.
 *
 * @param period the billing period, such as {@code 2026-12}
 * @param lines one line per member
 * @param total the sum of the lines
 */
public record PreInvoice(String period, NonEmptyList<Line> lines, Cents total) {

  /**
   * The amount billed for a member.
   *
   * @param memberId the member
   * @param amount the amount
   */
  public record Line(String memberId, Cents amount) {}
}
