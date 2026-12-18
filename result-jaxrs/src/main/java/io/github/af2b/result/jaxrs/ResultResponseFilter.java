package io.github.af2b.result.jaxrs;

import io.github.af2b.result.Result;
import io.github.af2b.result.Unit;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.core.GenericEntity;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Objects;

/**
 * Lets resource methods return a {@link Result} directly. Register it with the application:
 *
 * {@snippet class=io.github.af2b.result.jaxrs.snippets.JaxrsSnippetsTest region=filter}
 *
 * <p>A success keeps the status and the media type of the method, usually {@code 200 OK}, with the
 * value as the entity; a success holding {@link Unit} answers {@code 204 No Content} without an
 * entity. A failure answers the response that the mapper builds for its error, with its status,
 * entity, media type and headers, which replace those of the same name. Any other entity passes
 * through unchanged.
 *
 * @since 6
 */
@Provider
public class ResultResponseFilter implements ContainerResponseFilter {

  private static final int VALUE_TYPE = 0;

  private final ErrorMapper<Object> mapper;

  /** Describes the errors with {@link ErrorMapper#webApplicationExceptions()}. */
  public ResultResponseFilter() {
    this(ErrorMapper.webApplicationExceptions());
  }

  /**
   * Describes the errors with a mapper. The type of the errors is not known at run time, so the
   * mapper receives any error that a method returns.
   *
   * @param mapper describes the errors
   */
  public ResultResponseFilter(ErrorMapper<Object> mapper) {
    this.mapper = Objects.requireNonNull(mapper, "mapper");
  }

  @Override
  public void filter(ContainerRequestContext request, ContainerResponseContext response) {
    switch (response.getEntity()) {
      case Result.Ok<?, ?>(var value) when value == Unit.INSTANCE -> {
        response.setStatusInfo(Response.Status.NO_CONTENT);
        response.setEntity(null);
        // No content has no type: a client that reads the type would parse an empty body.
        response.getHeaders().remove(HttpHeaders.CONTENT_TYPE);
      }
      case Result.Ok<?, ?>(var value) ->
          response.setEntity(
              entityOf(value, response.getEntityType()),
              response.getEntityAnnotations(),
              response.getMediaType());
      case Result.Err<?, ?>(var error) -> answer(response, mapper.toResponse(error));
      // Any other entity, or none, is not a result: it passes through unchanged.
      case null, default -> {}
    }
  }

  // The value with the type that the resource method declares for it, so that a list of a
  // polymorphic type keeps the type ids of its elements. Without a declared parameterized type,
  // such as for a method that returns a Response, the class of the value is enough.
  private static Object entityOf(Object value, Type declared) {
    if (declared instanceof ParameterizedType result
        && result.getRawType() == Result.class
        && result.getActualTypeArguments()[VALUE_TYPE] instanceof ParameterizedType valueType
        && valueType.getRawType() instanceof Class<?> raw
        && raw.isInstance(value)) {
      return new GenericEntity<>(value, valueType);
    }
    return value;
  }

  private static void answer(ContainerResponseContext response, Response failure) {
    Objects.requireNonNull(failure, "response");
    response.setStatusInfo(failure.getStatusInfo());
    // The headers of the failure replace those of the same name; the media type comes last.
    failure
        .getHeaders()
        .forEach((name, values) -> response.getHeaders().put(name, new ArrayList<>(values)));
    response.setEntity(
        failure.getEntity(), response.getEntityAnnotations(), failure.getMediaType());
  }
}
