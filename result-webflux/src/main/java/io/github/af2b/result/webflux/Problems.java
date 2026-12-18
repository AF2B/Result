package io.github.af2b.result.webflux;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

// The problem detail of a failed response, as the clients read it. The JSON decoder of WebFlux
// reads a ProblemDetail without its extension members, so the members are read here, as RFC 9457
// describes them.
final class Problems {

  private static final String JSON_SUFFIX = "json";

  private Problems() {}

  // Whether a body may be a problem detail: application/json, or a type of JSON such as
  // application/problem+json.
  static boolean isJson(MediaType type) {
    return MediaType.APPLICATION_JSON.isCompatibleWith(type)
        || JSON_SUFFIX.equals(type.getSubtypeSuffix());
  }

  // The problem of a JSON object. A standard member whose value has the wrong type is ignored, as
  // RFC 9457 asks; the status of the response stands when the object has none, and any other
  // member becomes a property.
  static ProblemDetail fromJson(
      Map<String, ? extends @Nullable Object> members, HttpStatusCode status) {
    var problem = ProblemDetail.forStatus(status);
    members.forEach((name, value) -> {
      switch (name) {
        case "type" -> uri(value).ifPresent(problem::setType);
        case "title" -> text(value).ifPresent(problem::setTitle);
        case "status" -> {
          if (value instanceof Number number) {
            problem.setStatus(number.intValue());
          }
        }
        case "detail" -> text(value).ifPresent(problem::setDetail);
        case "instance" -> uri(value).ifPresent(problem::setInstance);
        default -> problem.setProperty(name, value);
      }
    });
    return problem;
  }

  private static Optional<String> text(@Nullable Object value) {
    return value instanceof String text ? Optional.of(text) : Optional.empty();
  }

  private static Optional<URI> uri(@Nullable Object value) {
    if (!(value instanceof String text)) {
      return Optional.empty();
    }
    try {
      return Optional.of(new URI(text));
    } catch (URISyntaxException invalid) {
      return Optional.empty();
    }
  }
}
