package io.github.af2b.result.spring.tx;

import java.util.ArrayList;
import java.util.List;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

/** A transaction manager without a database, which records how each transaction ended. */
public final class RecordingTransactions extends AbstractPlatformTransactionManager {

  private static final long serialVersionUID = 1L;

  // Lives as long as one test: never serialized.
  private final transient List<String> outcomes = new ArrayList<>();

  /** Records nothing yet. */
  public RecordingTransactions() {}

  public List<String> outcomes() {
    return List.copyOf(outcomes);
  }

  @Override
  protected Object doGetTransaction() {
    return new Object();
  }

  @Override
  protected void doBegin(Object transaction, TransactionDefinition definition) {}

  @Override
  protected void doCommit(DefaultTransactionStatus status) {
    outcomes.add("commit");
  }

  @Override
  protected void doRollback(DefaultTransactionStatus status) {
    outcomes.add("rollback");
  }
}
