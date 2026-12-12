package io.github.af2b.result.examples.billing;

import io.github.af2b.result.Result;

/**
 * An amount of money in cents: never a floating-point number, and the sum is checked.
 *
 * @param value the number of cents, never negative
 */
public record Cents(long value) {

  /** No money. */
  public static final Cents ZERO = new Cents(0);

  /** Rejects a negative amount. */
  public Cents {
    if (value < 0) {
      throw new IllegalArgumentException("An amount is never negative: " + value);
    }
  }

  /**
   * Adds two amounts.
   *
   * @param other the other amount
   * @return the sum, or {@link BillingError.AmountOverflow} when it does not fit
   */
  public Result<Cents, BillingError> plus(Cents other) {
    long sum = value + other.value;
    // Both are never negative: the sum overflows exactly when it wraps below zero.
    return sum < 0 ? Result.err(new BillingError.AmountOverflow()) : Result.ok(new Cents(sum));
  }
}
