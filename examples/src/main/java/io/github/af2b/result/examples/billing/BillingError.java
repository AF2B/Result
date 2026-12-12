package io.github.af2b.result.examples.billing;

/** Why a pre-invoice cannot be closed. */
public sealed interface BillingError {

  /**
   * The price table has no price for a plan.
   *
   * @param plan the plan
   */
  record UnknownPlan(String plan) implements BillingError {}

  /** The price table did not answer; a new attempt may succeed. */
  record PriceTableUnavailable() implements BillingError {}

  /** The total does not fit in a long number of cents. */
  record AmountOverflow() implements BillingError {}

  /** The contract has no member to bill. */
  record NoMembers() implements BillingError {}
}
