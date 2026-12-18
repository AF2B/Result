package io.github.af2b.result.examples.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import io.github.af2b.result.micrometer.ResultMeter;
import io.github.af2b.result.resilience4j.ResultRetries;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class PreInvoiceClosingTest {

  private static final String METER = "billing.preinvoice.close";
  private static final YearMonth DECEMBER = YearMonth.of(2026, 12);
  private static final Cents BASIC = new Cents(45_000);

  private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
  private int lookups;

  private PreInvoiceClosing closing(PriceTable prices) {
    var config = RetryConfig.custom().maxAttempts(3).waitDuration(Duration.ZERO).build();
    var retry =
        Retry.of(
            "prices",
            ResultRetries.<Cents, BillingError>retryingErrors(
                config, error -> error instanceof BillingError.PriceTableUnavailable));
    return new PreInvoiceClosing(prices, retry, ResultMeter.of(registry, METER));
  }

  private double closings(String outcome, String error) {
    return registry.get(METER).tag("outcome", outcome).tag("error", error).counter().count();
  }

  @Test
  void addsTheLines() {
    var closed =
        closing(plan -> Result.ok(BASIC))
            .close(DECEMBER, List.of(new Member("M-1", "BASIC"), new Member("M-2", "BASIC")));
    var lines =
        new NonEmptyList<>(
            new PreInvoice.Line("M-1", BASIC), List.of(new PreInvoice.Line("M-2", BASIC)));
    assertEquals(Result.ok(new PreInvoice(DECEMBER, lines, new Cents(90_000))), closed);
    assertEquals(1, closings("success", "none"));
  }

  @Test
  void retriesAPriceTableThatDoesNotAnswer() {
    PriceTable flaky =
        plan ->
            ++lookups < 3
                ? Result.err(new BillingError.PriceTableUnavailable())
                : Result.ok(BASIC);
    var closed = closing(flaky).close(DECEMBER, List.of(new Member("M-1", "BASIC")));
    assertEquals(BASIC, closed.toOptional().orElseThrow().total());
    assertEquals(3, lookups);
  }

  @Test
  void saysWhereAnUnknownPlanStoppedTheClosing() {
    var closed =
        closing(plan -> Result.err(new BillingError.UnknownPlan(plan)))
            .close(DECEMBER, List.of(new Member("M-1", "GOLD")));
    assertEquals(
        Result.err(ErrorContext.of(new BillingError.UnknownPlan("GOLD"), "closing period 2026-12")),
        closed);
    assertEquals(1, closings("error", "UnknownPlan"));
  }

  @Test
  void refusesAContractWithoutMembers() {
    var closed = closing(plan -> Result.ok(BASIC)).close(DECEMBER, List.of());
    assertEquals(
        new BillingError.NoMembers(), closed.errorOptional().orElseThrow().error());
  }

  @Test
  void refusesATotalThatOverflows() {
    var huge = new Cents(Long.MAX_VALUE);
    var closed =
        closing(plan -> Result.ok(huge))
            .close(DECEMBER, List.of(new Member("M-1", "BASIC"), new Member("M-2", "BASIC")));
    assertEquals(
        new BillingError.AmountOverflow(), closed.errorOptional().orElseThrow().error());
  }
}
