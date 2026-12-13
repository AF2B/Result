package io.github.af2b.result.spring;

import io.github.af2b.result.Result;
import jakarta.servlet.http.HttpServletResponse;
import java.lang.reflect.Type;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.HandlerMethodReturnValueHandler;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.HandlerMapping;

// Answers a result, returned alone or in an entity, as the entity it stands for, before Spring
// picks a converter for the result itself: the value and the problem are then negotiated with the
// client as if the method had returned them, a problem as Spring does for a ProblemDetail.
final class ResultReturnValueHandler implements HandlerMethodReturnValueHandler {

  private static final int VALUE_TYPE = 0;
  // The index that MethodParameter gives to the return value of a method.
  private static final int RETURN_VALUE = -1;
  private static final MethodParameter ENTITY = entityParameter();

  private final HandlerMethodReturnValueHandler entities;
  private final ProblemMapper<Object> mapper;

  ResultReturnValueHandler(HandlerMethodReturnValueHandler entities, ProblemMapper<Object> mapper) {
    this.entities = Objects.requireNonNull(entities, "entities");
    this.mapper = Objects.requireNonNull(mapper, "mapper");
  }

  @Override
  public boolean supportsReturnType(MethodParameter returnType) {
    if (Result.class.isAssignableFrom(returnType.getParameterType())) {
      return writesBody(returnType);
    }
    return entities.supportsReturnType(returnType);
  }

  @Override
  public void handleReturnValue(
      @Nullable Object returnValue,
      MethodParameter returnType,
      ModelAndViewContainer mavContainer,
      NativeWebRequest webRequest)
      throws Exception {
    Object body = returnValue instanceof HttpEntity<?> entity ? entity.getBody() : returnValue;
    if (!(body instanceof Result<?, ?> result)) {
      entities.handleReturnValue(returnValue, returnType, mavContainer, webRequest);
      return;
    }
    HttpStatusCode okStatus =
        returnValue instanceof ResponseEntity<?> given
            ? given.getStatusCode()
            : declaredStatus(webRequest);
    var answer = ResultResponses.toResponse(result, okStatus, mapper);
    var headers = new HttpHeaders();
    if (returnValue instanceof HttpEntity<?> entity) {
      headers.putAll(entity.getHeaders());
    }
    if (result instanceof Result.Err<?, ?>) {
      // Negotiated as Spring does for the ProblemDetail of an exception: problem+json when written
      // as JSON, whatever type the method produces for its values.
      headers.remove(HttpHeaders.CONTENT_TYPE);
      webRequest.removeAttribute(
          HandlerMapping.PRODUCIBLE_MEDIA_TYPES_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
    }
    entities.handleReturnValue(
        new ResponseEntity<>(answer.getBody(), headers, answer.getStatusCode()),
        new AnsweredParameter(returnType, bodyType(result, returnType)),
        mavContainer,
        webRequest);
  }

  // Whether a handler of Spring writes the entities that methods return.
  static boolean writesEntities(HandlerMethodReturnValueHandler handler) {
    return handler.supportsReturnType(ENTITY);
  }

  // As Spring does for @ResponseBody, on the method or on its class.
  private static boolean writesBody(MethodParameter returnType) {
    return returnType.hasMethodAnnotation(ResponseBody.class)
        || AnnotatedElementUtils.hasAnnotation(returnType.getContainingClass(), ResponseBody.class);
  }

  // The status Spring has set: that of @ResponseStatus, or 200 OK.
  private static HttpStatusCode declaredStatus(NativeWebRequest webRequest) {
    HttpServletResponse response = webRequest.getNativeResponse(HttpServletResponse.class);
    return response == null ? HttpStatus.OK : HttpStatusCode.valueOf(response.getStatus());
  }

  // The declared type of the body, so that a value is written as the method declares it: a list
  // of a polymorphic type keeps the type ids of its elements, for instance.
  private static ResolvableType bodyType(Result<?, ?> result, MethodParameter returnType) {
    if (result instanceof Result.Err<?, ?>) {
      return ResolvableType.forClass(ProblemDetail.class);
    }
    ResolvableType declared = ResolvableType.forMethodParameter(returnType);
    if (HttpEntity.class.isAssignableFrom(declared.toClass())) {
      declared = declared.as(HttpEntity.class).getGeneric();
    }
    ResolvableType value = declared.as(Result.class).getGeneric(VALUE_TYPE);
    return value.resolve() == null ? ResolvableType.forClass(Object.class) : value;
  }

  // A method that returns an entity, for the handlers to tell whether they write it. Read by
  // reflection.
  @SuppressWarnings("UnusedMethod")
  private static ResponseEntity<Object> entity() {
    return ResponseEntity.ok().build();
  }

  private static MethodParameter entityParameter() {
    var method = ReflectionUtils.findMethod(ResultReturnValueHandler.class, "entity");
    return new MethodParameter(Objects.requireNonNull(method, "entity"), RETURN_VALUE);
  }

  // The return type read as the entity the result stands for. Every other trait of the method,
  // such as its annotations, stays the same. The advice leaves the body it carries alone.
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
