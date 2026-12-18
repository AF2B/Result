package io.github.af2b.result.spring.boot;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.af2b.result.jackson3.ResultModule;
import io.github.af2b.result.spring.ResultResponseAdvice;
import io.github.af2b.result.webflux.ProblemMapper;
import io.github.af2b.result.webflux.ResultResponseHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springdoc.core.customizers.GlobalOperationComponentsCustomizer;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.web.reactive.accept.RequestedContentTypeResolver;
import org.springframework.web.reactive.accept.RequestedContentTypeResolverBuilder;

@ExtendWith(OutputCaptureExtension.class)
class ResultAutoConfigurationTest {

  private static final String NARROW_WARNING = "No ProblemMapper<Object> bean";

  private static final AutoConfigurations RESULTS =
      AutoConfigurations.of(ResultAutoConfiguration.class);

  @Configuration(proxyBeanMethods = false)
  static class WebFluxInfrastructure {
    @Bean
    ServerCodecConfigurer serverCodecConfigurer() {
      return ServerCodecConfigurer.create();
    }

    @Bean
    RequestedContentTypeResolver webFluxContentTypeResolver() {
      return new RequestedContentTypeResolverBuilder().build();
    }

    @Bean
    ReactiveAdapterRegistry webFluxAdapterRegistry() {
      return ReactiveAdapterRegistry.getSharedInstance();
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class OwnAdvice {
    static final ResultResponseAdvice ADVICE = new ResultResponseAdvice();

    @Bean
    ResultResponseAdvice ownAdvice() {
      return ADVICE;
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class OwnModule {
    static final ResultModule MODULE = new ResultModule();

    @Bean
    ResultModule ownModule() {
      return MODULE;
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class OwnHandler {
    static final ResultResponseHandler HANDLER =
        new ResultResponseHandler(
            ServerCodecConfigurer.create().getWriters(),
            new RequestedContentTypeResolverBuilder().build(),
            ReactiveAdapterRegistry.getSharedInstance(),
            ProblemMapper.errorResponses());

    @Bean
    ResultResponseHandler ownHandler() {
      return HANDLER;
    }
  }

  interface OrderError {}

  @Configuration(proxyBeanMethods = false)
  static class NarrowMappers {
    @Bean
    io.github.af2b.result.spring.ProblemMapper<OrderError> orderProblems() {
      return io.github.af2b.result.spring.ProblemMapper.errorResponses()::toProblem;
    }

    @Bean
    ProblemMapper<OrderError> reactiveOrderProblems() {
      return ProblemMapper.errorResponses()::toProblem;
    }
  }

  @Configuration(proxyBeanMethods = false)
  static class EveryErrorMapper {
    @Bean
    io.github.af2b.result.spring.ProblemMapper<Object> problems() {
      return io.github.af2b.result.spring.ProblemMapper.errorResponses();
    }

    @Bean
    ProblemMapper<Object> reactiveProblems() {
      return ProblemMapper.errorResponses();
    }
  }

  @Test
  void warnsWhenEveryMapperDescribesOneErrorTypeOnly(CapturedOutput output) {
    new WebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withUserConfiguration(NarrowMappers.class)
        .run(context -> assertTrue(context.containsBean("resultResponseAdvice")));
    assertTrue(output.getOut().contains(NARROW_WARNING + ", so errors"), output.getOut());
    assertTrue(output.getOut().contains("beans [orderProblems] describe"));
  }

  @Test
  void warnsOfNarrowReactiveMappers(CapturedOutput output) {
    new ReactiveWebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withUserConfiguration(WebFluxInfrastructure.class, NarrowMappers.class)
        .run(context -> assertTrue(context.containsBean("resultResponseHandler")));
    assertTrue(output.getOut().contains(NARROW_WARNING), output.getOut());
  }

  @Test
  void staysQuietWithAMapperOfEveryErrorOrNoneAtAll(CapturedOutput output) {
    new WebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withUserConfiguration(EveryErrorMapper.class, NarrowMappers.class)
        .run(context -> assertTrue(context.containsBean("resultResponseAdvice")));
    new ReactiveWebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withUserConfiguration(WebFluxInfrastructure.class, EveryErrorMapper.class)
        .run(context -> assertTrue(context.containsBean("resultResponseHandler")));
    new WebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .run(context -> assertTrue(context.containsBean("resultResponseAdvice")));
    assertFalse(output.getOut().contains(NARROW_WARNING), output.getOut());
  }

  @Test
  void configuresSpringMvcOnly() {
    new WebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .run(context -> {
          assertTrue(context.getBeansOfType(ResultResponseAdvice.class).size() == 1);
          assertTrue(context.getBeansOfType(ResultResponseHandler.class).isEmpty());
        });
  }

  @Test
  void configuresSpringWebFluxOnly() {
    new ReactiveWebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withUserConfiguration(WebFluxInfrastructure.class)
        .run(context -> {
          assertTrue(context.getBeansOfType(ResultResponseHandler.class).size() == 1);
          assertTrue(context.getBeansOfType(ResultResponseAdvice.class).isEmpty());
        });
  }

  @Test
  void configuresNoWebStackOutsideAWebApplication() {
    new ApplicationContextRunner()
        .withConfiguration(RESULTS)
        .run(context -> {
          assertTrue(context.getBeansOfType(ResultResponseAdvice.class).isEmpty());
          assertTrue(context.getBeansOfType(ResultResponseHandler.class).isEmpty());
        });
  }

  @Test
  void keepsTheBeansOfTheApplication() {
    new WebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withUserConfiguration(OwnAdvice.class)
        .run(context -> assertSame(OwnAdvice.ADVICE, context.getBean(ResultResponseAdvice.class)));
    new ReactiveWebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withUserConfiguration(WebFluxInfrastructure.class, OwnHandler.class)
        .run(context ->
            assertSame(OwnHandler.HANDLER, context.getBean(ResultResponseHandler.class)));
  }

  @Test
  void needsTheModuleOfTheStack() {
    new WebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withClassLoader(new FilteredClassLoader(ResultResponseAdvice.class))
        .run(context -> assertFalse(context.containsBean("resultResponseAdvice")));
    new ReactiveWebApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withUserConfiguration(WebFluxInfrastructure.class)
        .withClassLoader(new FilteredClassLoader(ResultResponseHandler.class))
        .run(context -> assertFalse(context.containsBean("resultResponseHandler")));
  }

  @Test
  void configuresSpringdocOnlyWhenPresent() {
    new ApplicationContextRunner()
        .withConfiguration(RESULTS)
        .run(context -> {
          assertTrue(context.containsBean("resultResponseWrapper"));
          assertTrue(context.containsBean("resultOperations"));
        });
    new ApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withClassLoader(new FilteredClassLoader(GlobalOperationComponentsCustomizer.class))
        .run(context -> {
          assertFalse(context.containsBean("resultResponseWrapper"));
          assertFalse(context.containsBean("resultOperations"));
        });
  }

  @Test
  void registersTheJsonModuleOnlyWhenPresent() {
    new ApplicationContextRunner()
        .withConfiguration(RESULTS)
        .run(context -> assertTrue(context.containsBean("resultJacksonModule")));
    new ApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withUserConfiguration(OwnModule.class)
        .run(context -> assertSame(OwnModule.MODULE, context.getBean(ResultModule.class)));
    new ApplicationContextRunner()
        .withConfiguration(RESULTS)
        .withClassLoader(new FilteredClassLoader(ResultModule.class))
        .run(context -> assertFalse(context.containsBean("resultJacksonModule")));
  }
}
