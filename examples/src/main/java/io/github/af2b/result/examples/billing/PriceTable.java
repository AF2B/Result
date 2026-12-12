package io.github.af2b.result.examples.billing;

import io.github.af2b.result.Result;

/** The monthly prices of the plans, usually from another service. */
@FunctionalInterface
public interface PriceTable {

  /**
   * Reads the monthly price of a plan.
   *
   * @param plan the plan
   * @return the price, or why it is missing
   */
  Result<Cents, BillingError> monthlyPrice(String plan);
}
