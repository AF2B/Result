package io.github.af2b.result.examples.billing;

import io.github.af2b.result.ErrorContext;
import io.github.af2b.result.NonEmptyList;
import io.github.af2b.result.Result;
import io.github.af2b.result.micrometer.ResultMeter;
import io.github.resilience4j.retry.Retry;
import java.time.YearMonth;
import java.util.List;
import java.util.function.Supplier;

/** Closes the pre-invoice of a billing period. */
public final class PreInvoiceClosing {

  private final PriceTable prices;
  private final Retry retry;
  private final ResultMeter<BillingError> closings;

  /**
   * Builds the closing.
   *
   * @param prices the price table
   * @param retry how to retry a price table that does not answer
   * @param closings counts the closings by outcome
   */
  public PreInvoiceClosing(PriceTable prices, Retry retry, ResultMeter<BillingError> closings) {
    this.prices = prices;
    this.retry = retry;
    this.closings = closings;
  }

  /**
   * Closes a period: prices every member, then adds the lines.
   *
   * @param period the billing period, such as {@code 2026-12}
   * @param members the members of the contract
   * @return the pre-invoice, or the first error with the steps that led to it
   */
  public Result<PreInvoice, ErrorContext<BillingError>> close(
      YearMonth period, List<Member> members) {
    Result<PreInvoice, BillingError> closed =
        NonEmptyList.<Member>from(members)
            .map(Result::<NonEmptyList<Member>, BillingError>ok)
            .orElseGet(() -> Result.err(new BillingError.NoMembers()))
            .flatMap(billed -> Result.traverse(billed.toList(), this::line))
            .flatMap(lines -> preInvoice(period, lines));
    return closings.record(closed).context(() -> "closing period " + period);
  }

  private Result<PreInvoice.Line, BillingError> line(Member member) {
    Supplier<Result<Cents, BillingError>> price =
        Retry.decorateSupplier(retry, () -> prices.monthlyPrice(member.plan()));
    return price.get().map(amount -> new PreInvoice.Line(member.id(), amount));
  }

  private static Result<PreInvoice, BillingError> preInvoice(
      YearMonth period, List<PreInvoice.Line> lines) {
    Result<Cents, BillingError> total = Result.ok(Cents.ZERO);
    for (PreInvoice.Line line : lines) {
      total = total.flatMap(sum -> sum.plus(line.amount()));
    }
    // The members were checked to be at least one, so the lines are too.
    var billed = NonEmptyList.from(lines).orElseThrow();
    return total.map(sum -> new PreInvoice(period, billed, sum));
  }
}
