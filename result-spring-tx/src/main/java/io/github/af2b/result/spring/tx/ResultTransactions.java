package io.github.af2b.result.spring.tx;

import io.github.af2b.result.Result;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Runs work that gives a result in a transaction, and rolls the transaction back when the result is
 * an error. An exception rolls it back too, as with any Spring transaction:
 *
 * {@snippet class=io.github.af2b.result.spring.tx.snippets.TransactionSnippetsTest region=execute}
 *
 * @since 7
 */
public final class ResultTransactions {

  private ResultTransactions() {}

  /**
   * Runs work in a transaction that commits on a success and rolls back on an error.
   *
   * @param <T> type of the value
   * @param <E> type of the error
   * @param transactions runs the transaction, such as a {@code TransactionTemplate}
   * @param work gives the result; never {@code null}
   * @return the result of the work, once the transaction has committed or rolled back
   * @throws NullPointerException if an argument is {@code null} or the work gives {@code null}
   */
  public static <T, E> Result<T, E> execute(
      TransactionOperations transactions,
      Supplier<? extends Result<? extends T, ? extends E>> work) {
    Objects.requireNonNull(transactions, "transactions");
    Objects.requireNonNull(work, "work");
    Result<? extends T, ? extends E> outcome =
        transactions.execute(status -> {
          Result<? extends T, ? extends E> given = Objects.requireNonNull(work.get(), "result");
          if (given.isErr()) {
            status.setRollbackOnly();
          }
          return given;
        });
    return widened(Objects.requireNonNull(outcome, "result"));
  }

  // Results are immutable, so a result of a subtype is safely a result of its supertype.
  @SuppressWarnings("unchecked")
  private static <T, E> Result<T, E> widened(Result<? extends T, ? extends E> result) {
    return (Result<T, E>) result;
  }
}
