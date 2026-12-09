package io.github.af2b.result.spring.boot;

import io.github.af2b.result.Result;
import io.github.af2b.result.spring.ResultResponseAdvice;
import io.github.af2b.result.webflux.ResultResponseHandler;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.http.codec.ServerCodecConfigurer;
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
 *       value, as the response does.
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
      "org.springframework.boot.webflux.autoconfigure.WebFluxAutoConfiguration"
    })
public class ResultAutoConfiguration {

  /** Built by Spring Boot. */
  public ResultAutoConfiguration() {}

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
  @ConditionalOnClass(name = "io.github.af2b.result.spring.ResultResponseAdvice")
  static class ServletResults {

    @Bean
    @ConditionalOnMissingBean
    ResultResponseAdvice resultResponseAdvice(
        ObjectProvider<io.github.af2b.result.spring.ProblemMapper<Object>> mappers) {
      return new ResultResponseAdvice(
          mappers.getIfAvailable(io.github.af2b.result.spring.ProblemMapper::responseStatuses));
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
        ObjectProvider<io.github.af2b.result.webflux.ProblemMapper<Object>> mappers) {
      return new ResultResponseHandler(
          serverCodecConfigurer.getWriters(),
          webFluxContentTypeResolver,
          webFluxAdapterRegistry,
          mappers.getIfAvailable(io.github.af2b.result.webflux.ProblemMapper::responseStatuses));
    }
  }

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnClass(name = "org.springdoc.core.utils.SpringDocUtils")
  static class OpenApiResults {

    // The response is the value of the result, so the documentation shows the value instead.
    @Bean
    InitializingBean resultResponseWrapper() {
      return () -> SpringDocUtils.getConfig().addResponseWrapperToIgnore(Result.class);
    }
  }
}
