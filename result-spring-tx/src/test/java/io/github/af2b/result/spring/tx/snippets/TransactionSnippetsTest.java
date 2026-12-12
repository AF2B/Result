package io.github.af2b.result.spring.tx.snippets;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.af2b.result.Result;
import io.github.af2b.result.spring.tx.RecordingTransactions;
import io.github.af2b.result.spring.tx.ResultRollbackAdvisor;
import io.github.af2b.result.spring.tx.ResultTransactions;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.interceptor.TransactionAttributeSource;
import org.springframework.transaction.support.TransactionTemplate;

/** The examples of the Javadoc of the module. */
class TransactionSnippetsTest {

  record Transfer(String from, String to, long cents) {}

  @Test
  void execute() {
    var manager = new RecordingTransactions();
    var transactions = new TransactionTemplate(manager);
    long balance = 100;

    // @start region=execute
    Result<Transfer, String> transfer =
        ResultTransactions.execute(
            transactions,
            () ->
                balance >= 250
                    ? Result.ok(new Transfer("A", "B", 250))
                    : Result.err("insufficient funds"));
    // The error rolled the transaction back.
    // @end

    assertEquals(Result.err("insufficient funds"), transfer);
    assertEquals(List.of("rollback"), manager.outcomes());
  }

  // @start region=advisor
  @Configuration
  @EnableTransactionManagement
  static class Transactions {

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static ResultRollbackAdvisor resultRollbackAdvisor(
        TransactionAttributeSource transactionAttributeSource) {
      return new ResultRollbackAdvisor(transactionAttributeSource);
    }
  }

  // @end

  @Test
  void advisor() {
    try (var context = new AnnotationConfigApplicationContext()) {
      context.register(Transactions.class);
      context.registerBean(RecordingTransactions.class);
      context.refresh();
      assertEquals(1, context.getBeansOfType(ResultRollbackAdvisor.class).size());
    }
  }
}
