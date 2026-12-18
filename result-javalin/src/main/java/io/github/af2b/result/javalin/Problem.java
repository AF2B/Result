package io.github.af2b.result.javalin;

import io.javalin.http.HttpStatus;
import java.net.URI;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The body of an RFC 9457 problem detail, written as JSON by the JSON mapper of Javalin.
 *
 * @param type identifies the kind of problem; {@code about:blank} when the status says it all
 * @param title the summary of the kind of problem, such as the reason phrase of the status
 * @param status the HTTP status, from 100 to 599
 * @param detail the explanation of this occurrence, or {@code null} to show none
 * @since 9
 */
// The nullness annotation is optional at run time, so its module is not re-exported.
@SuppressWarnings("exports")
public record Problem(URI type, String title, int status, @Nullable String detail) {

  /** The media type of a problem detail written as JSON. */
  public static final String MEDIA_TYPE = "application/problem+json";

  /** The type of a problem that the status describes alone. */
  public static final URI BLANK = URI.create("about:blank");

  private static final int FIRST_STATUS = 100;
  private static final int LAST_STATUS = 599;
  private static final String UNKNOWN_TITLE_PREFIX = "HTTP ";

  /** Rejects a missing type or title, and a status that HTTP does not have. */
  public Problem {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(title, "title");
    if (status < FIRST_STATUS || status > LAST_STATUS) {
      throw new IllegalArgumentException("Not an HTTP status: " + status);
    }
  }

  /**
   * The problem that a status describes, titled with its reason phrase.
   *
   * @param status the status
   * @param detail the explanation of this occurrence, or {@code null} to show none
   * @return the problem
   */
  public static Problem of(HttpStatus status, @Nullable String detail) {
    Objects.requireNonNull(status, "status");
    return new Problem(BLANK, status.getMessage(), status.getCode(), detail);
  }

  /**
   * The problem that a status code describes, titled with its reason phrase, or with the code alone
   * when Javalin knows no reason phrase for it.
   *
   * @param status the status code, from 100 to 599
   * @param detail the explanation of this occurrence, or {@code null} to show none
   * @return the problem
   */
  public static Problem of(int status, @Nullable String detail) {
    var known = HttpStatus.forStatus(status);
    return known == HttpStatus.UNKNOWN
        ? new Problem(BLANK, UNKNOWN_TITLE_PREFIX + status, status, detail)
        : of(known, detail);
  }
}
