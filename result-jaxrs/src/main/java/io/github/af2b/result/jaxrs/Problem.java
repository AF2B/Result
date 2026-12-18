package io.github.af2b.result.jaxrs;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.net.URI;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The body of an RFC 9457 problem detail, written as JSON by the JSON provider of the server.
 *
 * @param type identifies the kind of problem; {@code about:blank} when the status says it all
 * @param title the summary of the kind of problem, such as the reason phrase of the status
 * @param status the HTTP status
 * @param detail the explanation of this occurrence, or {@code null} to show none
 * @since 6
 */
// The nullness annotation is optional at run time, so its module is not re-exported.
@SuppressWarnings("exports")
public record Problem(URI type, String title, int status, @Nullable String detail) {

  /** The media type of a problem detail written as JSON. */
  public static final MediaType MEDIA_TYPE = new MediaType("application", "problem+json");

  /** The type of a problem that the status describes alone. */
  public static final URI BLANK = URI.create("about:blank");

  private static final String UNKNOWN_TITLE_PREFIX = "HTTP ";

  /** Rejects a missing type or title. */
  public Problem {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(title, "title");
  }

  /**
   * Builds the response of a problem that the status describes, as {@code
   * application/problem+json}.
   *
   * @param status the status, whose reason phrase becomes the title; a status without one, such as
   *     a custom {@code 499}, is titled with its code alone, as {@code HTTP 499}
   * @param detail the explanation of this occurrence, or {@code null} to show none
   * @return the response
   */
  public static Response response(Response.StatusType status, @Nullable String detail) {
    Objects.requireNonNull(status, "status");
    var problem = new Problem(BLANK, titleOf(status), status.getStatusCode(), detail);
    return Response.status(status).type(MEDIA_TYPE).entity(problem).build();
  }

  private static String titleOf(Response.StatusType status) {
    String reason = status.getReasonPhrase();
    return reason == null || reason.isBlank()
        ? UNKNOWN_TITLE_PREFIX + status.getStatusCode()
        : reason;
  }
}
