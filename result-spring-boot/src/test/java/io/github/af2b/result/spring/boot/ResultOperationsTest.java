package io.github.af2b.result.spring.boot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.SpecVersion;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springdoc.core.utils.SpringDocAnnotationsUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.method.HandlerMethod;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** The documentation of answers that hold Unit, read operation by operation. */
class ResultOperationsTest {

  private static final String OK = "200";
  private static final String NO_CONTENT = "204";
  private static final String ANY = "*/*";
  private static final String JSON = "application/json";

  @SuppressWarnings("unused")
  static final class Methods {
    Result<Unit, String> unit() {
      return Result.ok(Unit.INSTANCE);
    }

    ResponseEntity<Result<Unit, String>> entity() {
      return ResponseEntity.ok(unit());
    }

    CompletableFuture<Result<Unit, String>> future() {
      return CompletableFuture.completedFuture(unit());
    }

    Callable<Result<Unit, String>> callable() {
      return this::unit;
    }

    DeferredResult<Result<Unit, String>> deferred() {
      return new DeferredResult<>();
    }

    Mono<Result<Unit, String>> mono() {
      return Mono.just(unit());
    }

    Flux<Result<Unit, String>> flux() {
      return Flux.just(unit());
    }

    Result<String, String> value() {
      return Result.ok("value");
    }

    Unit plain() {
      return Unit.INSTANCE;
    }
  }

  private final Components components = new Components();
  private final ResultOperations operations = new ResultOperations();

  private static HandlerMethod method(String name) throws NoSuchMethodException {
    return new HandlerMethod(new Methods(), Methods.class.getDeclaredMethod(name));
  }

  private Schema<?> schemaOf(Class<?> type, SpecVersion version) {
    return SpringDocAnnotationsUtils.extractSchema(components, type, null, null, version);
  }

  private Content contentOf(Schema<?>... schemas) {
    var content = new Content();
    var types = List.of(ANY, JSON);
    for (int index = 0; index < schemas.length; index++) {
      content.addMediaType(types.get(index), new MediaType().schema(schemas[index]));
    }
    return content;
  }

  private static Operation answering(String code, ApiResponse response) {
    return new Operation().responses(new ApiResponses().addApiResponse(code, response));
  }

  private Operation documentedUnit(SpecVersion version) {
    return answering(OK, new ApiResponse().content(contentOf(schemaOf(Unit.class, version))));
  }

  @Test
  void documentsNoContentForAResultOfUnit() throws Exception {
    for (var name : List.of("unit", "entity", "future", "callable", "deferred", "mono")) {
      for (var version : SpecVersion.values()) {
        var operation = documentedUnit(version);
        var customized = operations.customize(operation, components, method(name));
        assertSame(operation, customized, name);
        assertEquals(List.of(NO_CONTENT), List.copyOf(operation.getResponses().keySet()), name);
        var noContent = operation.getResponses().get(NO_CONTENT);
        assertEquals("No Content", noContent.getDescription(), name);
        assertNull(noContent.getContent(), name);
      }
    }
  }

  @Test
  void keepsTheAnswersOfOtherMethods() throws Exception {
    for (var name : List.of("flux", "value", "plain")) {
      var operation = documentedUnit(SpecVersion.V31);
      operations.customize(operation, components, method(name));
      assertEquals(List.of(OK), List.copyOf(operation.getResponses().keySet()), name);
    }
  }

  @Test
  void keepsTheAnswersThatDoNotDocumentUnit() throws Exception {
    var string = schemaOf(String.class, SpecVersion.V31);
    var unit = schemaOf(Unit.class, SpecVersion.V31);
    var withoutSchema = new Content().addMediaType(ANY, new MediaType());
    for (var response :
        List.of(
            new ApiResponse(),
            new ApiResponse().content(new Content()),
            new ApiResponse().content(withoutSchema),
            new ApiResponse().content(contentOf(string)),
            new ApiResponse().content(contentOf(unit, string)))) {
      var operation = answering(OK, response);
      operations.customize(operation, components, method("unit"));
      assertEquals(List.of(OK), List.copyOf(operation.getResponses().keySet()));
      assertSame(response, operation.getResponses().get(OK));
    }
  }

  @Test
  void leavesAnOperationWithoutResponses() throws Exception {
    var operation = new Operation();
    assertSame(operation, operations.customize(operation, components, method("unit")));
    assertNull(operation.getResponses());
    assertSame(operation, operations.customize(operation, method("unit")));
  }
}
