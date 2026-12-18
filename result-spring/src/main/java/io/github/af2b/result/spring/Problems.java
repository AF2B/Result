package io.github.af2b.result.spring;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

// The problem detail of a failed response, as the clients read it.
final class Problems {

  // The status codes that HttpStatusCode accepts. A problem detail whose body gives no status has
  // 0, below them.
  private static final int FIRST_STATUS_CODE = 100;
  private static final int LAST_STATUS_CODE = 999;
  private static final String JSON_SUFFIX = "json";

  private Problems() {}

  // Whether a body may be a problem detail: application/json, or a type of JSON such as
  // application/problem+json.
  static boolean isJson(MediaType type) {
    return MediaType.APPLICATION_JSON.isCompatibleWith(type)
        || JSON_SUFFIX.equals(type.getSubtypeSuffix());
  }

  // The problem read from the body, with the status of the response when the body has none, or one
  // that is not an HTTP status code, or the bare problem of the status when there is no body.
  static ProblemDetail withStatus(@Nullable ProblemDetail read, HttpStatusCode status) {
    if (read == null) {
      return ProblemDetail.forStatus(status);
    }
    if (read.getStatus() < FIRST_STATUS_CODE || read.getStatus() > LAST_STATUS_CODE) {
      read.setStatus(status.value());
    }
    return read;
  }
}
