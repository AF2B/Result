package io.github.af2b.result.spring.tx;

import io.github.af2b.result.Result;
import java.lang.reflect.Method;
import java.util.Objects;
import org.aopalliance.aop.Advice;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.Pointcut;
import org.springframework.aop.support.AbstractPointcutAdvisor;
import org.springframework.aop.support.AopUtils;
import org.springframework.aop.support.StaticMethodMatcherPointcut;
import org.springframework.core.BridgeMethodResolver;
import org.springframework.transaction.NoTransactionException;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.interceptor.TransactionAttributeSource;

/**
 * Rolls back the transaction of a {@code @Transactional} method that returns an error. Spring rolls
 * back only on exceptions, so without it a method that returns {@code Result.err(...)} commits
 * whatever it wrote before giving up.
 *
 * <p>Declare it as an infrastructure bean, next to {@code @EnableTransactionManagement}; with
 * Spring Boot, {@code result-spring-boot} declares it:
 *
 * {@snippet class=io.github.af2b.result.spring.tx.snippets.TransactionSnippetsTest region=advisor}
 *
 * <p>It applies to methods that return a {@link Result} and have a transaction attribute, including
 * those that implement a generic method, such as {@code R run()} of an interface whose {@code R} is
 * a result. It must run inside the transaction, so its order is the lowest, {@code
 * Ordered.LOWEST_PRECEDENCE}; with {@code @EnableTransactionManagement}, declare it after that
 * annotation or give the transactions a higher precedence. When it runs outside the transaction it
 * fails loudly instead of letting the error commit. An error of a method that joins an outer
 * transaction marks the whole transaction for rollback, as an exception does. Methods that return a
 * {@code CompletionStage} are not covered: their transaction ends before the stage completes.
 * Neither are those that return a {@code Mono} or a {@code Flux} of results in a reactive
 * transaction, which commits unless the publisher signals an exception.
 *
 * @since 7
 */
public final class ResultRollbackAdvisor extends AbstractPointcutAdvisor {

  private static final long serialVersionUID = 1L;

  private final transient TransactionAttributeSource attributes;

  /**
   * Applies to the methods that have a transaction attribute in a source.
   *
   * @param attributes the transaction attributes, such as the {@code transactionAttributeSource}
   *     bean of Spring
   */
  public ResultRollbackAdvisor(TransactionAttributeSource attributes) {
    this.attributes = Objects.requireNonNull(attributes, "attributes");
  }

  @Override
  public Pointcut getPointcut() {
    return new StaticMethodMatcherPointcut() {
      // The method called may be that of a generic interface, declared to return Object: the
      // method of the target, past its bridge, tells whether it returns a result.
      @Override
      public boolean matches(Method method, Class<?> targetClass) {
        Method specific =
            BridgeMethodResolver.findBridgedMethod(
                AopUtils.getMostSpecificMethod(method, targetClass));
        return Result.class.isAssignableFrom(specific.getReturnType())
            && attributes.getTransactionAttribute(method, targetClass) != null;
      }
    };
  }

  @Override
  public Advice getAdvice() {
    return (MethodInterceptor) ResultRollbackAdvisor::rollBackOnError;
  }

  private static @Nullable Object rollBackOnError(MethodInvocation invocation) throws Throwable {
    Object outcome = invocation.proceed();
    if (outcome instanceof Result.Err<?, ?>) {
      try {
        TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
      } catch (NoTransactionException outside) {
        throw new IllegalStateException(
            "ResultRollbackAdvisor runs outside the transaction of "
                + invocation.getMethod()
                + ": give the transaction advisor a higher precedence.",
            outside);
      }
    }
    return outcome;
  }
}
