package io.github.af2b.result.spring;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

// The problem detail of a failed response, as the clients read it.
final class Problems {

  // The status a problem detail has when its body does not give one.
  private static final int NO_STATUS = 0;
  private static final String JSON_SUFFIX = "json";

  private Problems() {}

  // Whether a body may be a problem detail: application/json, or a type of JSON such as
  // application/problem+json.
  static boolean isJson(MediaType type) {
    return MediaType.APPLICATION_JSON.isCompatibleWith(type)
        || JSON_SUFFIX.equals(type.getSubtypeSuffix());
  }

  // The problem read from the body, with the status of the response when the body has none, or
  // the bare problem of the status when there is no body to read.
  static ProblemDetail withStatus(@Nullable ProblemDetail read, HttpStatusCode status) {
    if (read == null) {
      return ProblemDetail.forStatus(status);
    }
    if (read.getStatus() == NO_STATUS) {
      read.setStatus(status.value());
    }
    return read;
  }
}
