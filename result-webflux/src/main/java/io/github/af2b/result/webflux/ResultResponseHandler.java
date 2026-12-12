package io.github.af2b.result.webflux;

import io.github.af2b.result.Result;
import java.util.List;
import java.util.Objects;
import org.springframework.core.MethodParameter;
import org.springframework.core.Ordered;
import org.springframework.core.ReactiveAdapter;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.util.ReflectionUtils;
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
  // The index that MethodParameter gives to the return value of a method.
  private static final int RETURN_VALUE = -1;
  private static final MethodParameter ENTITY = entityParameter();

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
                  ENTITY,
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

  // The entity to write for a result, or for an entity whose body may be a result.
  private HttpEntity<?> response(ServerWebExchange exchange, Object value) {
    if (value instanceof Result<?, ?> result) {
      return ResultResponses.toResponse(result, declaredStatus(exchange), mapper);
    }
    var entity = (HttpEntity<?>) value;
    if (!(entity.getBody() instanceof Result<?, ?> body)) {
      return entity;
    }
    HttpStatusCode okStatus =
        entity instanceof ResponseEntity<?> given
            ? given.getStatusCode()
            : declaredStatus(exchange);
    var answer = ResultResponses.toResponse(body, okStatus, mapper);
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

  // The type that the entity handler reads to write the body: any object. Read by reflection.
  @SuppressWarnings("UnusedMethod")
  private static ResponseEntity<Object> entity() {
    return ResponseEntity.ok().build();
  }

  private static MethodParameter entityParameter() {
    var method = ReflectionUtils.findMethod(ResultResponseHandler.class, "entity");
    return new MethodParameter(Objects.requireNonNull(method, "entity"), RETURN_VALUE);
  }
}
