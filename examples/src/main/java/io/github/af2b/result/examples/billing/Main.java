package io.github.af2b.result.examples.billing;

import io.github.af2b.result.Result;
import io.github.af2b.result.micrometer.ResultMeter;
import io.github.af2b.result.resilience4j.ResultRetries;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/** Closes two periods of a synthetic contract and prints the outcome. */
public final class Main {

  private static final int ATTEMPTS = 3;
  private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);
  private static final YearMonth DECEMBER = YearMonth.of(2026, 12);
  private static final Map<String, Cents> PRICES =
      Map.of("BASIC", new Cents(45_000), "PREMIUM", new Cents(120_000));

  private Main() {}

  /**
   * Runs the example.
   *
   * @param arguments not used
   */
  public static void main(String[] arguments) {
    var registry = new SimpleMeterRegistry();
    PriceTable prices =
        plan -> Result.ofNullable(PRICES.get(plan), () -> new BillingError.UnknownPlan(plan));
    var retry =
        Retry.of(
            "prices",
            ResultRetries.<Cents, BillingError>retryingErrors(
                RetryConfig.custom().maxAttempts(ATTEMPTS).waitDuration(Duration.ZERO).build(),
                error -> error instanceof BillingError.PriceTableUnavailable));
    var closing =
        new PreInvoiceClosing(prices, retry, ResultMeter.of(registry, "billing.preinvoice.close"));

    var basic = new Member("M-001", "BASIC");
    System.out.println(closing.close(NOVEMBER, List.of(basic, new Member("M-002", "PREMIUM"))));
    closing
        .close(DECEMBER, List.of(basic, new Member("M-003", "GOLD")))
        .ifErr(error -> System.out.println(error.describe()));
  }
}
