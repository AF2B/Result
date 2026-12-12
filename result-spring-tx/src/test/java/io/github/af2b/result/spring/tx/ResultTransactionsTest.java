package io.github.af2b.result.spring.tx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.af2b.result.Result;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

class ResultTransactionsTest {

  private final RecordingTransactions manager = new RecordingTransactions();
  private final TransactionTemplate transactions = new TransactionTemplate(manager);

  @Test
  void commitsASuccess() {
    Result<Integer, String> booked = ResultTransactions.execute(transactions, () -> Result.ok(3));
    assertEquals(Result.ok(3), booked);
    assertEquals(List.of("commit"), manager.outcomes());
  }

  @Test
  void rollsBackAnError() {
    Result<Integer, String> booked =
        ResultTransactions.execute(transactions, () -> Result.err("refused"));
    assertEquals(Result.err("refused"), booked);
    assertEquals(List.of("rollback"), manager.outcomes());
  }

  @Test
  void rejectsNull() {
    TransactionOperations nothing =
        new TransactionOperations() {
          @Override
          public <T> T execute(
              org.springframework.transaction.support.TransactionCallback<T> action) {
            return null;
          }
        };
    assertThrows(
        NullPointerException.class, () -> ResultTransactions.execute(null, () -> Result.ok(1)));
    assertThrows(NullPointerException.class, () -> ResultTransactions.execute(transactions, null));
    assertThrows(
        NullPointerException.class, () -> ResultTransactions.execute(transactions, () -> null));
    assertThrows(
        NullPointerException.class, () -> ResultTransactions.execute(nothing, () -> Result.ok(1)));
    assertEquals(List.of("rollback"), manager.outcomes());
  }
}
