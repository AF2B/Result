package io.github.af2b.result.webflux;

import io.github.af2b.result.Result;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.ReactiveAdapter;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.web.reactive.HandlerResult;
import org.springframework.web.reactive.HandlerResultHandler;
import org.springframework.web.reactive.accept.RequestedContentTypeResolver;
import org.springframework.web.reactive.result.method.annotation.ResponseEntityResultHandler;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Lets controller methods return a {@link Result}, or a single-value reactive type of a result such
 * as a {@code Mono}. Declare it as a bean next to the WebFlux configuration:
 *
 * {@snippet class=io.github.af2b.result.webflux.snippets.WebFluxSnippetsTest region=handler}
 *
 * <p>The responses are those of {@link ResultResponses#toResponse(Result, ProblemMapper)}: the
 * value with the status of the {@code @ResponseStatus} of the method or its class, {@code 200 OK}
 * without one, nothing with {@code 204 No Content} for {@code Unit}, or the problem detail of the
 * error with its status, as {@code application/problem+json}. A {@code Mono} that completes empty
 * fails the request, as a result is never {@code null}.
 *
 * <p>A result may also be the body of a {@code ResponseEntity}: a value keeps the status and the
 * headers of the entity, and an error answers its problem with the headers of the entity.
 *
 * @since 6
 */
public class ResultResponseHandler implements HandlerResultHandler, Ordered {

  // Before ResponseEntityResultHandler and ResponseBodyResultHandler, which would write the
  // result itself as the body.
  private static final int ORDER = -1;
  private static final int VALUE_TYPE = 0;

  private final ResponseEntityResultHandler entities;
  private final ReactiveAdapterRegistry adapters;
  private final ProblemMapper<Object> mapper;

  /**
   * Writes the responses with the codecs and the content negotiation of WebFlux.
   *
   * @param writers the message writers, such as those of the {@code ServerCodecConfigurer} bean
   * @param contentTypes the content negotiation, such as the {@code webFluxContentTypeResolver}
   *     bean
   * @param adapters the reactive types, such as the {@code webFluxAdapterRegistry} bean
   * @param mapper describes the errors; it receives any error that a controller returns
   */
  public ResultResponseHandler(
      List<HttpMessageWriter<?>> writers,
      RequestedContentTypeResolver contentTypes,
      ReactiveAdapterRegistry adapters,
      ProblemMapper<Object> mapper) {
    this.adapters = Objects.requireNonNull(adapters, "adapters");
    this.mapper = Objects.requireNonNull(mapper, "mapper");
    this.entities = new ResponseEntityResultHandler(writers, contentTypes, adapters);
  }

  @Override
  public boolean supports(HandlerResult result) {
    ResolvableType type = result.getReturnType();
    ReactiveAdapter adapter = adapters.getAdapter(type.toClass());
    if (adapter == null) {
      return carriesResult(type);
    }
    return !adapter.isMultiValue() && carriesResult(type.getGeneric());
  }

  @Override
  public Mono<Void> handleResult(ServerWebExchange exchange, HandlerResult result) {
    return resolved(result)
        .switchIfEmpty(Mono.error(() -> new NullPointerException("The controller gave no result.")))
        .flatMap(value -> {
          var answer =
              new HandlerResult(
                  result.getHandler(),
                  response(exchange, value),
                  new AnsweredParameter(
                      result.getReturnTypeSource(),
                      bodyType(carried(value), result.getReturnType())),
                  result.getBindingContext());
          return entities.handleResult(exchange, answer);
        });
  }

  @Override
  public int getOrder() {
    return ORDER;
  }

  // A result, or an entity whose body is declared to be one.
  private static boolean carriesResult(ResolvableType type) {
    Class<?> declared = type.toClass();
    return Result.class.isAssignableFrom(declared)
        || (HttpEntity.class.isAssignableFrom(declared)
            && Result.class.isAssignableFrom(type.as(HttpEntity.class).getGeneric().toClass()));
  }

  // The result a value carries: the value itself or the body of an entity, or null for an entity
  // whose body is no result.
  private static @Nullable Result<?, ?> carried(Object value) {
    if (value instanceof Result<?, ?> result) {
      return result;
    }
    return ((HttpEntity<?>) value).getBody() instanceof Result<?, ?> body ? body : null;
  }

  // The declared type of the body, so that a value is written as the method declares it: a list
  // of a polymorphic type keeps the type ids of its elements, for instance.
  private ResolvableType bodyType(@Nullable Result<?, ?> carried, ResolvableType returnType) {
    if (carried == null) {
      return ResolvableType.forClass(Object.class);
    }
    if (carried instanceof Result.Err<?, ?>) {
      return ResolvableType.forClass(ProblemDetail.class);
    }
    ResolvableType declared = returnType;
    if (adapters.getAdapter(declared.toClass()) != null) {
      declared = declared.getGeneric();
    }
    if (HttpEntity.class.isAssignableFrom(declared.toClass())) {
      declared = declared.as(HttpEntity.class).getGeneric();
    }
    ResolvableType value = declared.as(Result.class).getGeneric(VALUE_TYPE);
    return value.resolve() == null ? ResolvableType.forClass(Object.class) : value;
  }

  // The mapper of the exchange: a translating mapper takes the locale of the request.
  private ProblemMapper<Object> mapper(ServerWebExchange exchange) {
    if (!(mapper instanceof LocalizedProblemMapper<Object> localized)) {
      return mapper;
    }
    Locale locale = exchange.getLocaleContext().getLocale();
    return locale == null ? localized : localized.in(locale);
  }

  // The entity to write for a result, or for an entity whose body may be a result.
  private HttpEntity<?> response(ServerWebExchange exchange, Object value) {
    var problems = mapper(exchange);
    if (value instanceof Result<?, ?> result) {
      return ResultResponses.toResponse(result, declaredStatus(exchange), problems);
    }
    var entity = (HttpEntity<?>) value;
    if (!(entity.getBody() instanceof Result<?, ?> body)) {
      return entity;
    }
    HttpStatusCode okStatus =
        entity instanceof ResponseEntity<?> given
            ? given.getStatusCode()
            : declaredStatus(exchange);
    var answer = ResultResponses.toResponse(body, okStatus, problems);
    // The headers of the answer, such as the content type of a problem, replace those of the
    // entity.
    var headers = HttpHeaders.copyOf(entity.getHeaders());
    headers.putAll(answer.getHeaders());
    return new ResponseEntity<>(answer.getBody(), headers, answer.getStatusCode());
  }

  // The status WebFlux has set: that of @ResponseStatus, or 200 OK.
  private static HttpStatusCode declaredStatus(ServerWebExchange exchange) {
    HttpStatusCode declared = exchange.getResponse().getStatusCode();
    return declared == null ? HttpStatus.OK : declared;
  }

  private Mono<Object> resolved(HandlerResult result) {
    Object value = result.getReturnValue();
    if (value == null || value instanceof Result<?, ?> || value instanceof HttpEntity<?>) {
      return Mono.justOrEmpty(value);
    }
    ReactiveAdapter adapter =
        Objects.requireNonNull(adapters.getAdapter(value.getClass()), "adapter");
    return Mono.from(adapter.toPublisher(value));
  }

  // The return type read as the entity the result stands for, whose body the entity handler
  // writes. Every other trait of the method, such as its annotations, stays the same.
  static final class AnsweredParameter extends MethodParameter {

    private final Type entityType;

    AnsweredParameter(MethodParameter original, ResolvableType bodyType) {
      super(original);
      this.entityType =
          ResolvableType.forClassWithGenerics(ResponseEntity.class, bodyType).getType();
    }

    private AnsweredParameter(AnsweredParameter original) {
      super(original);
      this.entityType = original.entityType;
    }

    @Override
    public Class<?> getParameterType() {
      return ResponseEntity.class;
    }

    @Override
    public Type getGenericParameterType() {
      return entityType;
    }

    @Override
    public AnsweredParameter clone() {
      return new AnsweredParameter(this);
    }
  }
}
