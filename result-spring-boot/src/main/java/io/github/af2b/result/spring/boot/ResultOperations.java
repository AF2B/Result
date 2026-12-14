package io.github.af2b.result.spring.boot;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionStage;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.customizers.GlobalOperationComponentsCustomizer;
import org.springdoc.core.utils.SpringDocAnnotationsUtils;
import org.springframework.core.ReactiveAdapter;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.method.HandlerMethod;

// Documents a success holding Unit as the handlers of results answer it: 204 No Content, with no
// body. springdoc has documented the value, Unit itself, with the status of the method.
final class ResultOperations implements GlobalOperationComponentsCustomizer {

  private static final int HELD = 0;
  // Types that hold the answer of a method, which springdoc documents as what they hold.
  private static final List<Class<?>> HOLDERS =
      List.of(HttpEntity.class, CompletionStage.class, Callable.class, DeferredResult.class);
  private static final String NO_CONTENT = String.valueOf(HttpStatus.NO_CONTENT.value());

  @Override
  public Operation customize(Operation operation, HandlerMethod handlerMethod) {
    return operation;
  }

  @Override
  public Operation customize(
      Operation operation, Components components, HandlerMethod handlerMethod) {
    ApiResponses responses = operation.getResponses();
    if (responses == null || !answersUnit(handlerMethod)) {
      return operation;
    }
    for (Map.Entry<String, ApiResponse> response : List.copyOf(responses.entrySet())) {
      if (documentsUnit(response.getValue().getContent(), components)) {
        responses.remove(response.getKey());
        responses.addApiResponse(
            NO_CONTENT, new ApiResponse().description(HttpStatus.NO_CONTENT.getReasonPhrase()));
      }
    }
    return operation;
  }

  // Whether the method answers with a result whose success holds Unit.
  private static boolean answersUnit(HandlerMethod handlerMethod) {
    ResolvableType result =
        answeredResult(
            ResolvableType.forMethodReturnType(
                handlerMethod.getMethod(), handlerMethod.getBeanType()));
    return result != null && result.as(Result.class).getGeneric(HELD).resolve() == Unit.class;
  }

  // The result a method answers with, inside the types springdoc sees through, or null.
  private static @Nullable ResolvableType answeredResult(ResolvableType type) {
    Class<?> raw = type.toClass();
    if (Result.class.isAssignableFrom(raw)) {
      return type;
    }
    for (Class<?> holder : HOLDERS) {
      if (holder.isAssignableFrom(raw)) {
        return answeredResult(type.as(holder).getGeneric(HELD));
      }
    }
    ReactiveAdapter adapter = ReactiveAdapterRegistry.getSharedInstance().getAdapter(raw);
    if (adapter != null && !adapter.isMultiValue()) {
      return answeredResult(type.getGeneric(HELD));
    }
    return null;
  }

  // Whether springdoc has documented Unit as the content of a response.
  private static boolean documentsUnit(@Nullable Content content, Components components) {
    if (content == null || content.isEmpty()) {
      return false;
    }
    for (MediaType media : content.values()) {
      Schema<?> schema = media.getSchema();
      if (schema == null
          || !schema.equals(
              SpringDocAnnotationsUtils.extractSchema(
                  components, Unit.class, null, null, schema.getSpecVersion()))) {
        return false;
      }
    }
    return true;
  }
}
