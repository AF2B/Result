package io.github.af2b.result.spring.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.spring.tx.ResultRollbackAdvisor;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

class TransactionalApplicationTest {

  /** A transaction manager without a database, which records how each transaction ended. */
  static final class RecordingTransactions extends AbstractPlatformTransactionManager {

    private static final long serialVersionUID = 1L;

    // Lives as long as one test: never serialized.
    private final transient List<String> outcomes = new ArrayList<>();

    List<String> outcomes() {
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

  static class Ledger {
    @Transactional
    Result<Integer, String> book(int amount) {
      return amount < 0 ? Result.err("negative") : Result.ok(amount);
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class Application {
    @Bean
    RecordingTransactions transactionManager() {
      return new RecordingTransactions();
    }

    @Bean
    Ledger ledger() {
      return new Ledger();
    }
  }

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  TransactionAutoConfiguration.class, ResultAutoConfiguration.class))
          .withUserConfiguration(Application.class);

  @Test
  void rollsBackTheTransactionOfAnError() {
    runner.run(context -> {
      var ledger = context.getBean(Ledger.class);
      assertEquals(Result.ok(1), ledger.book(1));
      assertEquals(Result.err("negative"), ledger.book(-1));
      assertEquals(
          List.of("commit", "rollback"), context.getBean(RecordingTransactions.class).outcomes());
    });
  }

  @Test
  void needsTransactions() {
    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(ResultAutoConfiguration.class))
        .run(
            context -> assertEquals(0, context.getBeansOfType(ResultRollbackAdvisor.class).size()));
  }
}
