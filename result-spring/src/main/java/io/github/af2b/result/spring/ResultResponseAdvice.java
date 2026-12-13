package io.github.af2b.result.spring;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryAware;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.method.support.HandlerMethodReturnValueHandler;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Lets {@code @ResponseBody} methods, those of a {@code @RestController} included, return a {@link
 * Result} directly. Declare it as a bean:
 *
 * {@snippet class=io.github.af2b.result.spring.snippets.SpringSnippetsTest region=advice}
 *
 * <p>The responses are those of {@link ResultResponses#toResponse(Result, ProblemMapper)}: the
 * value with the status of the {@code @ResponseStatus} of the method or its class, {@code 200 OK}
 * without one, nothing with {@code 204 No Content} for {@code Unit}, or the problem detail of the
 * error with its status.
 *
 * <p>As a bean of the application context, it answers a result before Spring picks a converter for
 * it: the value and the problem are negotiated with the client as if the method had returned them,
 * the problem as Spring does for a {@code ProblemDetail}, so that a client accepting only HTML or
 * plain text still reads the problem as {@code application/problem+json}. Outside a context, as in
 * a standalone {@code MockMvc}, it rewrites the body once Spring has picked a converter for the
 * result: a problem written as JSON is sent as {@code application/problem+json}; in another format,
 * it keeps the type negotiated with the client.
 *
 * @since 4
 */
@ControllerAdvice
public class ResultResponseAdvice
    implements ResponseBodyAdvice<Object>, BeanFactoryAware, SmartInitializingSingleton {

  private final ProblemMapper<Object> mapper;
  private @Nullable BeanFactory beans;

  /** Describes the errors with {@link ProblemMapper#errorResponses()}. */
  public ResultResponseAdvice() {
    this(ProblemMapper.errorResponses());
  }

  /**
   * Describes the errors with a mapper. The type of the errors is not known at run time, so the
   * mapper receives any error that a controller returns.
   *
   * @param mapper describes the errors
   */
  public ResultResponseAdvice(ProblemMapper<Object> mapper) {
    this.mapper = Objects.requireNonNull(mapper, "mapper");
  }

  /**
   * Keeps the bean factory, whose handler adapters receive the handler of results.
   *
   * @param beanFactory the bean factory of the advice
   */
  @Override
  public void setBeanFactory(BeanFactory beanFactory) {
    this.beans = beanFactory;
  }

  /**
   * Puts the handler of results first in every handler adapter of the context, once they are ready.
   */
  @Override
  public void afterSingletonsInstantiated() {
    if (beans instanceof ListableBeanFactory listable) {
      listable.getBeanProvider(RequestMappingHandlerAdapter.class).forEach(this::install);
    }
  }

  // A result may also come as the body of a ResponseEntity: the body itself is checked on write.
  // A body the handler of results has answered is no longer a result to rewrite.
  @Override
  public boolean supports(
      MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
    if (returnType instanceof ResultReturnValueHandler.AnsweredParameter) {
      return false;
    }
    Class<?> type = returnType.getParameterType();
    return Result.class.isAssignableFrom(type) || HttpEntity.class.isAssignableFrom(type);
  }

  // The annotation is optional at run time, so its module is not re-exported.
  @SuppressWarnings("exports")
  @Override
  public @Nullable Object beforeBodyWrite(
      @Nullable Object body,
      MethodParameter returnType,
      MediaType selectedContentType,
      Class<? extends HttpMessageConverter<?>> selectedConverterType,
      ServerHttpRequest request,
      ServerHttpResponse response) {
    if (!(body instanceof Result<?, ?> result)) {
      return body;
    }
    var entity = ResultResponses.toResponse(result, HttpStatus.OK, mapper);
    // A value keeps the status Spring has set: that of @ResponseStatus, or 200 OK.
    if (!(result instanceof Result.Ok<?, ?> success) || success.value() == Unit.INSTANCE) {
      response.setStatusCode(entity.getStatusCode());
    }
    // A problem is announced as JSON only when it is written as JSON, not as XML for instance.
    MediaType problemType = entity.getHeaders().getContentType();
    if (problemType != null && selectedContentType.isCompatibleWith(MediaType.APPLICATION_JSON)) {
      response.getHeaders().setContentType(problemType);
    }
    return entity.getBody();
  }

  // Once per adapter, in front of the handlers Spring has set, writing through the handler of its
  // entities.
  private void install(RequestMappingHandlerAdapter adapter) {
    List<HandlerMethodReturnValueHandler> handlers = adapter.getReturnValueHandlers();
    if (handlers == null
        || handlers.stream().anyMatch(ResultReturnValueHandler.class::isInstance)) {
      return;
    }
    handlers.stream()
        .filter(ResultReturnValueHandler::writesEntities)
        .findFirst()
        .ifPresent(entities -> {
          var installed = new ArrayList<HandlerMethodReturnValueHandler>();
          installed.add(new ResultReturnValueHandler(entities, mapper));
          installed.addAll(handlers);
          adapter.setReturnValueHandlers(installed);
        });
  }
}
