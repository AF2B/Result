package io.github.af2b.result.spring.tx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.Result;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.core.Ordered;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAttributeSource;

class ResultRollbackAdvisorTest {

  /** A ledger that books amounts, refusing negative ones. */
  static class Ledger {

    @Transactional
    Result<Integer, String> book(int amount) {
      return amount < 0 ? Result.err("negative: " + amount) : Result.ok(amount);
    }

    @Transactional
    String describe() {
      return "ledger";
    }

    @Transactional
    Result<Integer, String> fail() {
      throw new IllegalStateException("broken");
    }

    Result<Integer, String> preview(int amount) {
      return Result.err("preview: " + amount);
    }
  }

  /** A command whose result type its implementations choose. */
  interface Command<R> {
    R run(int amount);
  }

  /** Books an amount through the generic command, refusing negative ones. */
  static class Booking implements Command<Result<Integer, String>> {

    @Transactional
    @Override
    public Result<Integer, String> run(int amount) {
      return amount < 0 ? Result.err("negative: " + amount) : Result.ok(amount);
    }
  }

  @Configuration(proxyBeanMethods = false)
  @EnableTransactionManagement
  static class Commands {

    @Bean
    RecordingTransactions transactionManager() {
      return new RecordingTransactions();
    }

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static ResultRollbackAdvisor resultRollbackAdvisor(
        TransactionAttributeSource transactionAttributeSource) {
      return new ResultRollbackAdvisor(transactionAttributeSource);
    }

    @Bean
    Booking booking() {
      return new Booking();
    }
  }

  // Proxies the class, as Spring Boot does, instead of the interface.
  @Configuration(proxyBeanMethods = false)
  @EnableTransactionManagement(proxyTargetClass = true)
  static class ClassCommands extends Commands {}

  @Configuration(proxyBeanMethods = false)
  @EnableTransactionManagement
  static class Transactions {

    @Bean
    RecordingTransactions transactionManager() {
      return new RecordingTransactions();
    }

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static ResultRollbackAdvisor resultRollbackAdvisor(
        TransactionAttributeSource transactionAttributeSource) {
      return new ResultRollbackAdvisor(transactionAttributeSource);
    }

    @Bean
    Ledger ledger() {
      return new Ledger();
    }
  }

  // The advisor runs first, outside the transaction.
  @Configuration(proxyBeanMethods = false)
  @EnableTransactionManagement
  static class Misordered {

    @Bean
    RecordingTransactions transactionManager() {
      return new RecordingTransactions();
    }

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static ResultRollbackAdvisor resultRollbackAdvisor(
        TransactionAttributeSource transactionAttributeSource) {
      var advisor = new ResultRollbackAdvisor(transactionAttributeSource);
      advisor.setOrder(Ordered.HIGHEST_PRECEDENCE);
      return advisor;
    }

    @Bean
    Ledger ledger() {
      return new Ledger();
    }
  }

  private static List<String> outcomes(AnnotationConfigApplicationContext context) {
    return context.getBean(RecordingTransactions.class).outcomes();
  }

  @Test
  void commitsASuccess() {
    try (var context = new AnnotationConfigApplicationContext(Transactions.class)) {
      assertEquals(Result.ok(5), context.getBean(Ledger.class).book(5));
      assertEquals(List.of("commit"), outcomes(context));
    }
  }

  @Test
  void rollsBackAnError() {
    try (var context = new AnnotationConfigApplicationContext(Transactions.class)) {
      assertEquals(Result.err("negative: -5"), context.getBean(Ledger.class).book(-5));
      assertEquals(List.of("rollback"), outcomes(context));
    }
  }

  @Test
  @SuppressWarnings("unchecked")
  void rollsBackAnErrorOfAGenericMethod() {
    for (var configuration : List.of(Commands.class, ClassCommands.class)) {
      try (var context = new AnnotationConfigApplicationContext(configuration)) {
        Command<Result<Integer, String>> command = context.getBean(Command.class);
        assertEquals(Result.err("negative: -5"), command.run(-5));
        assertEquals(Result.ok(5), command.run(5));
        assertEquals(List.of("rollback", "commit"), outcomes(context), configuration.getName());
      }
    }
  }

  @Test
  void leavesOtherReturnTypesAndExceptionsToSpring() {
    try (var context = new AnnotationConfigApplicationContext(Transactions.class)) {
      var ledger = context.getBean(Ledger.class);
      assertEquals("ledger", ledger.describe());
      assertThrows(IllegalStateException.class, ledger::fail);
      assertEquals(List.of("commit", "rollback"), outcomes(context));
    }
  }

  @Test
  void leavesMethodsWithoutTransactionsAlone() {
    try (var context = new AnnotationConfigApplicationContext(Transactions.class)) {
      assertEquals(Result.err("preview: 1"), context.getBean(Ledger.class).preview(1));
      assertEquals(List.of(), outcomes(context));
    }
  }

  @Test
  void failsWhenItRunsOutsideTheTransaction() {
    try (var context = new AnnotationConfigApplicationContext(Misordered.class)) {
      var ledger = context.getBean(Ledger.class);
      assertEquals(Result.ok(1), ledger.book(1));
      var thrown = assertThrows(IllegalStateException.class, () -> ledger.book(-1));
      assertTrue(thrown.getMessage().contains("higher precedence"), thrown.getMessage());
    }
  }

  @Test
  void runsInsideEveryOtherAdvisor() {
    var advisor = new ResultRollbackAdvisor((method, type) -> null);
    assertEquals(Ordered.LOWEST_PRECEDENCE, advisor.getOrder());
  }

  @Test
  void rejectsNull() {
    assertThrows(NullPointerException.class, () -> new ResultRollbackAdvisor(null));
  }
}
