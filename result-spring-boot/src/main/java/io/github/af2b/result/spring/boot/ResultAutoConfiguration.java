package io.github.af2b.result.spring.boot;

import io.github.af2b.result.Result;
import io.github.af2b.result.jackson3.ResultModule;
import io.github.af2b.result.spring.ResultResponseAdvice;
import io.github.af2b.result.spring.tx.ResultRollbackAdvisor;
import io.github.af2b.result.webflux.ResultResponseHandler;
import java.util.Arrays;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springdoc.core.customizers.GlobalOperationComponentsCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.transaction.interceptor.TransactionAttributeSource;
import org.springframework.web.reactive.accept.RequestedContentTypeResolver;

/**
 * Lets the controllers of a Spring Boot application return a {@link Result}, with nothing to
 * declare. It applies when the application has {@code result-spring} for Spring MVC or {@code
 * result-webflux} for Spring WebFlux, and configures the one that matches the application:
 *
 * <ul>
 *   <li>a {@link ResultResponseAdvice} for Spring MVC;
 *   <li>a {@link ResultResponseHandler} for Spring WebFlux;
 *   <li>with springdoc, the documentation of a method that returns a result shows the schema of its
 *       value, as the response does, and a success holding {@code Unit} as {@code 204 No Content}
 *       with no body, since 8;
 *   <li>with {@code result-spring-tx} and transactions, a {@code ResultRollbackAdvisor}: a
 *       {@code @Transactional} method that returns an error rolls back, since 7;
 *   <li>with {@code result-jackson3}, its {@code ResultModule}, which Spring Boot adds to the JSON
 *       mapper of the application: a result inside a body is written and read as {@code {"ok":
 *       value}} or {@code {"err": error}}, since 8.
 * </ul>
 *
 * <p>The errors are described by the {@code ProblemMapper<Object>} bean of the stack when there is
 * one, and otherwise by {@code ProblemMapper.responseStatuses()}. An advice or a handler declared
 * by the application replaces the one of this configuration.
 *
 * @since 6
 */
@AutoConfiguration(
    afterName = {
      "org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration",
      "org.springframework.boot.webflux.autoconfigure.WebFluxAutoConfiguration",
      "org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration"
    })
public class ResultAutoConfiguration {

  /** Built by Spring Boot. */
  public ResultAutoConfiguration() {}

  private static final Log LOG = LogFactory.getLog(ResultAutoConfiguration.class);

  // Only a ProblemMapper<Object> describes the errors of every controller. A mapper of one error
  // type is left out, and the errors would answer the default problems without a word.
  private static void warnOfNarrowMappers(ListableBeanFactory beans, Class<?> mapperType) {
    String[] narrow = beans.getBeanNamesForType(mapperType);
    if (narrow.length > 0) {
      LOG.warn(
          "No ProblemMapper<Object> bean, so errors answer the problems of"
              + " ProblemMapper.responseStatuses(). The ProblemMapper beans "
              + Arrays.toString(narrow)
              + " describe one error type only: declare a ProblemMapper<Object>.");
    }
  }

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
  @ConditionalOnClass(name = "io.github.af2b.result.spring.ResultResponseAdvice")
  static class ServletResults {

    @Bean
    @ConditionalOnMissingBean
    ResultResponseAdvice resultResponseAdvice(
        ObjectProvider<io.github.af2b.result.spring.ProblemMapper<Object>> mappers,
        ListableBeanFactory beans) {
      return new ResultResponseAdvice(
          mappers.getIfAvailable(() -> {
            warnOfNarrowMappers(beans, io.github.af2b.result.spring.ProblemMapper.class);
            return io.github.af2b.result.spring.ProblemMapper.responseStatuses();
          }));
    }
  }

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
  @ConditionalOnClass(name = "io.github.af2b.result.webflux.ResultResponseHandler")
  static class ReactiveResults {

    @Bean
    @ConditionalOnMissingBean
    ResultResponseHandler resultResponseHandler(
        ServerCodecConfigurer serverCodecConfigurer,
        RequestedContentTypeResolver webFluxContentTypeResolver,
        ReactiveAdapterRegistry webFluxAdapterRegistry,
        ObjectProvider<io.github.af2b.result.webflux.ProblemMapper<Object>> mappers,
        ListableBeanFactory beans) {
      return new ResultResponseHandler(
          serverCodecConfigurer.getWriters(),
          webFluxContentTypeResolver,
          webFluxAdapterRegistry,
          mappers.getIfAvailable(() -> {
            warnOfNarrowMappers(beans, io.github.af2b.result.webflux.ProblemMapper.class);
            return io.github.af2b.result.webflux.ProblemMapper.responseStatuses();
          }));
    }
  }

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnClass(name = "io.github.af2b.result.jackson3.ResultModule")
  static class JsonResults {

    // Spring Boot adds every Jackson module bean to the JSON mapper it builds.
    @Bean
    @ConditionalOnMissingBean
    ResultModule resultJacksonModule() {
      return new ResultModule();
    }
  }

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnClass(name = "org.springdoc.core.customizers.GlobalOperationComponentsCustomizer")
  static class OpenApiResults {

    // The response is the value of the result, so the documentation shows the value instead.
    @Bean
    InitializingBean resultResponseWrapper() {
      return () -> SpringDocUtils.getConfig().addResponseWrapperToIgnore(Result.class);
    }

    // A success holding Unit answers 204 No Content, with no body.
    @Bean
    GlobalOperationComponentsCustomizer resultOperations() {
      return new ResultOperations();
    }
  }

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnClass(name = "io.github.af2b.result.spring.tx.ResultRollbackAdvisor")
  @ConditionalOnBean(TransactionAttributeSource.class)
  static class TransactionResults {

    // Registered after the transaction advisor of Spring Boot, so it runs inside the transaction.
    @Bean
    @ConditionalOnMissingBean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static ResultRollbackAdvisor resultRollbackAdvisor(
        TransactionAttributeSource transactionAttributeSource) {
      return new ResultRollbackAdvisor(transactionAttributeSource);
    }
  }
}
